"""Generate docs/registry.html: a searchable, self-contained registry of every item/block the mod adds or changes.

Run from the project root:  python scripts/gen_registry.py  [--no-gradle]
Reads lang, models, textures, recipes (JSON + the Java-coded Tool Station / Clay Kiln / Fletching recipes), tags,
docs/registry_notes.json (Swedish) and docs/registry_notes_en.json (English, same keys; missing keys fall back to Swedish
and are listed as warnings). The page has a Svenska / English toggle.

3D models (scripts/registry_models.py): mobs come from build/model_export/models.json, written by the dev-only Java
exporter (`./gradlew exportModels`, source set src/modelexport, not in the mod jar). When that file is missing or older
than the Java sources / entity textures, this script runs gradlew exportModels itself (needs the build/moddev artifacts;
--no-gradle skips that and uses the old file, with a warning). Blocks and multiblocks are built from the model JSON.
Thumbnails are embedded PNGs; the interactive 3D viewer loads three.js r128 from cdnjs (needs internet).
Needs Python with Pillow and numpy. Never crashes on bad input: problems are collected as warnings and printed at the end.
"""
import base64
import glob
import gzip
import io
import json
import os
import re
import sys
import zipfile

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import registry_models  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
JAVA = os.path.join(ROOT, "src", "main", "java", "com", "mechanical")
JAR_GLOB = os.path.join(ROOT, "build", "moddev", "artifacts", "minecraft-patched-*-merged.jar")
NOTES = os.path.join(ROOT, "docs", "registry_notes.json")
NOTES_EN = os.path.join(ROOT, "docs", "registry_notes_en.json")
OUT = os.path.join(ROOT, "docs", "registry.html")
GUIDE = os.path.join(ROOT, "docs", "progression.json")
MOD = "mechanical"
ICON = 64  # embedded picture size (nearest-neighbour)

WARN = []


def warn(msg):
    WARN.append(msg)


# ---------------------------------------------------------------- resources (mod folder first, then vanilla jar)

_jar = None
for _p in sorted(glob.glob(JAR_GLOB)):
    try:
        _jar = zipfile.ZipFile(_p)
    except Exception as e:
        warn(f"kan inte öppna {_p}: {e}")
if _jar is None:
    warn("hittade ingen merged minecraft-jar: vanilla-bilder och taggar saknas")
_jar_names = set(_jar.namelist()) if _jar else set()


def read_res(path):
    """path like 'assets/minecraft/models/item/x.json'. Mod resources win over the jar."""
    p = os.path.join(RES, *path.split("/"))
    if os.path.isfile(p):
        with open(p, "rb") as f:
            return f.read()
    if path in _jar_names:
        return _jar.read(path)
    return None


def read_json(path):
    raw = read_res(path)
    if raw is None:
        return None
    try:
        return json.loads(raw.decode("utf-8"))
    except Exception as e:
        warn(f"trasig JSON {path}: {e}")
        return None


def split_id(rid, default="minecraft"):
    rid = rid.lstrip("#")
    return rid.split(":", 1) if ":" in rid else (default, rid)


def full_id(rid):
    ns, p = split_id(rid)
    return f"{ns}:{p}"


# ---------------------------------------------------------------- tags

_tag_cache = {}


def tag_members(tag, depth=0):
    """'#ns:path' -> list of item ids (mod tag files merged with the jar's, nested tags expanded)."""
    tag = "#" + full_id(tag)
    if tag in _tag_cache:
        return _tag_cache[tag]
    _tag_cache[tag] = []  # guards against cycles
    ns, p = split_id(tag)
    out = []
    sources = []
    modfile = os.path.join(RES, "data", ns, "tags", "item", *p.split("/")) + ".json"
    jarpath = f"data/{ns}/tags/item/{p}.json"
    mod = None
    if os.path.isfile(modfile):
        try:
            with open(modfile, encoding="utf-8") as f:
                mod = json.load(f)
            sources.append(mod)
        except Exception as e:
            warn(f"trasig tagg {modfile}: {e}")
    if (mod is None or not mod.get("replace")) and jarpath in _jar_names:
        try:
            sources.append(json.loads(_jar.read(jarpath)))
        except Exception as e:
            warn(f"trasig tagg {jarpath}: {e}")
    if not sources:
        warn(f"okänd tagg {tag}")
    for src in sources:
        for v in src.get("values", []):
            v = v.get("id") if isinstance(v, dict) else v
            if not isinstance(v, str):
                continue
            if v.startswith("#"):
                if depth < 10:
                    out += tag_members(v, depth + 1)
            else:
                out.append(full_id(v))
    out = list(dict.fromkeys(out))
    _tag_cache[tag] = out
    return out


# ---------------------------------------------------------------- pictures

_img_cache = {}  # texture ref -> (frames, frame ms)
IMAGES = {}      # key -> data uri (embedded once each)


def texture_frames(ref):
    """All frames of a texture (animated strips give several) plus the frame time in ms, or ([], 0)."""
    ns, p = split_id(ref)
    key = f"{ns}:{p}"
    if key in _img_cache:
        return _img_cache[key]
    raw = read_res(f"assets/{ns}/textures/{p}.png")
    frames, ms = [], 0
    if raw:
        try:
            img = Image.open(io.BytesIO(raw)).convert("RGBA")
            w = img.width
            frames = [img.crop((0, y, w, y + w)) for y in range(0, max(img.height - w, 0) + 1, w)]
            # shortcut: plays strip frames in order, ignores a custom "frames" list in .mcmeta
            meta = read_json(f"assets/{ns}/textures/{p}.png.mcmeta") or {}
            ms = 50 * (meta.get("animation", {}).get("frametime") or 1)
        except Exception as e:
            warn(f"kan inte läsa textur {key}: {e}")
    _img_cache[key] = (frames, ms)
    return _img_cache[key]


def load_texture(ref, frame=0):
    frames = texture_frames(ref)[0]
    return frames[frame % len(frames)] if frames else None


def model_textures(model_ref, depth=0):
    """Texture map of a model with its parents merged in, '#var' references resolved."""
    ns, p = split_id(model_ref)
    m = read_json(f"assets/{ns}/models/{p}.json")
    if m is None or depth > 15:
        return {}
    tex = model_textures(m["parent"], depth + 1) if "parent" in m and not m["parent"].startswith("builtin") else {}
    tex.update(m.get("textures", {}))
    for _ in range(5):
        for k, v in tex.items():
            if isinstance(v, str) and v.startswith("#"):
                tex[k] = tex.get(v[1:], v)
    if depth:  # parents keep their "#var" entries so the child's textures can fill them in
        return tex
    return {k: v for k, v in tex.items() if isinstance(v, str) and not v.startswith("#")}


def iso_cube(top, side):
    """Small isometric block picture from a top and a side texture."""
    out = Image.new("RGBA", (ICON, ICON))
    px = out.load()
    h = ICON / 2
    q = ICON / 4
    for y in range(ICON):
        for x in range(ICON):
            fx, fy = x + 0.5, y + 0.5
            u = ((fx - h) / h + fy / q) / 2
            v = (fy / q - (fx - h) / h) / 2
            if 0 <= u < 1 and 0 <= v < 1:
                tex, shade = top, 1.0
            elif fx < h:
                u = fx / h
                v = (fy - q - q * u) / h
                tex, shade = side, 0.8
            else:
                u = (fx - h) / h
                v = (fy - h + q * u) / h
                tex, shade = side, 0.62
            if not (0 <= u < 1 and 0 <= v < 1):
                continue
            r, g, b, a = tex.getpixel((int(u * tex.width), int(v * tex.height)))
            px[x, y] = (int(r * shade), int(g * shade), int(b * shade), a)
    return out


def picture_from_model(model_ref, frame=0):
    tex = model_textures(model_ref)
    if not tex:
        return None
    if "layer0" not in tex and "cross" not in tex:
        top = tex.get("top") or tex.get("end") or tex.get("all")
        side = tex.get("side") or tex.get("all")
        if top and side:
            t, s = load_texture(top, frame), load_texture(side, frame)
            if t and s:
                return iso_cube(t, s)
    for k in ("layer0", "cross", "front", "side", "all", "top", "texture", "particle"):
        if k in tex and load_texture(tex[k]):
            return load_texture(tex[k], frame)
    for v in tex.values():
        if load_texture(v):
            return load_texture(v, frame)
    return None


def model_animation(model_ref):
    """(frame count, frame time ms) of the most animated texture a model uses."""
    best = (1, 0)
    for v in model_textures(model_ref).values():
        n, ms = len(texture_frames(v)[0]), texture_frames(v)[1]
        if n > best[0]:
            best = (n, ms)
    return best


def all_models(node, out):
    """Every model an item definition can show (count stacks, states...), in-hand-only display_context branches skipped."""
    if isinstance(node, dict):
        if node.get("property") == "minecraft:display_context":
            gui = [c for c in node.get("cases", []) if "gui" in (c.get("when") if isinstance(c.get("when"), list) else [c.get("when")])]
            for c in gui or [{"model": node.get("fallback")}]:
                all_models(c.get("model"), out)
            return out
        for key in ("model", "base"):
            if isinstance(node.get(key), str) and node[key] not in out:
                out.append(node[key])
        # fallback / on_false first: that is the default look (e.g. a single item of a count-dispatched stack)
        for k in sorted(node, key=lambda k: k not in ("fallback", "on_false")):
            if isinstance(node[k], (dict, list)):
                all_models(node[k], out)
    elif isinstance(node, list):
        for v in node:
            all_models(v, out)
    return out


def first_model(node):
    """First model reference in an item-model definition (fallback / on_false first, like the default look)."""
    if isinstance(node, dict):
        for key in ("fallback", "on_false"):
            if key in node:
                r = first_model(node[key])
                if r:
                    return r
        if isinstance(node.get("model"), str):
            return node["model"]
        if isinstance(node.get("base"), str):
            return node["base"]
        for v in node.values():
            r = first_model(v)
            if r:
                return r
    elif isinstance(node, list):
        for v in node:
            r = first_model(v)
            if r:
                return r
    return None


def frames_from_model(m):
    """[(image, ms)] for one model: its animation frames, or just the still picture."""
    n, ms = model_animation(m)
    out = [(picture_from_model(m, f), ms) for f in range(n)]
    return [(i, t) for i, t in out if i is not None]


def picture(item_id):
    """Returns an image key (into IMAGES) or None. Items with several looks (stack sizes, states, animated textures)
    become an animated PNG cycling through them."""
    if item_id in _pic_done:
        return _pic_done[item_id]
    ns, p = split_id(item_id)
    frames = []
    try:
        idef = read_json(f"assets/{ns}/items/{p}.json")
        if idef:
            for m in all_models(idef.get("model"), []):
                fr = frames_from_model(m)
                # several models: hold each look a while; an animated texture keeps its own timing
                frames += [(i, t if len(fr) > 1 else 700) for i, t in fr]
        if not frames:
            bs = read_json(f"assets/{ns}/blockstates/{p}.json")
            if bs:
                m = first_model(bs.get("variants") or bs.get("multipart"))
                if m:
                    frames = frames_from_model(m)
        if not frames:
            for d in ("item", "block"):
                fr, ms = texture_frames(f"{ns}:{d}/{p}")
                if fr:
                    frames = [(f, ms) for f in fr]
                    break
    except Exception as e:
        warn(f"bild för {item_id} misslyckades: {e}")
        frames = []
    # drop looks identical to the previous one (e.g. two count models sharing a texture)
    uniq = []
    for img, ms in frames:
        if not uniq or img.tobytes() != uniq[-1][0].tobytes() or img.size != uniq[-1][0].size:
            uniq.append((img, ms))
    if len(uniq) > 1 and uniq[0][0].tobytes() == uniq[-1][0].tobytes():
        uniq.pop()
    key = None
    if uniq:
        size = max(i.width for i, _ in uniq), max(i.height for i, _ in uniq)
        imgs = []
        for img, _ in uniq:
            if img.size != size:
                img = img.resize(size, Image.NEAREST)
            if img.width < ICON:
                f = max(1, ICON // img.width)
                img = img.resize((img.width * f, img.height * f), Image.NEAREST)
            imgs.append(img)
        buf = io.BytesIO()
        if len(imgs) > 1:
            imgs[0].save(buf, "PNG", save_all=True, append_images=imgs[1:], duration=[ms or 700 for _, ms in uniq],
                         loop=0, disposal=1, blend=0)
        else:
            imgs[0].save(buf, "PNG", optimize=True)
        key = item_id
        IMAGES[key] = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")
    else:
        warn(f"ingen bild för {item_id}")
    _pic_done[item_id] = key
    return key


_pic_done = {}

# ---------------------------------------------------------------- names

MOD_LANG = read_json(f"assets/{MOD}/lang/en_us.json") or {}
VAN_LANG = read_json("assets/minecraft/lang/en_us.json") or {}


def name_of(item_id):
    ns, p = split_id(item_id)
    lang = MOD_LANG if ns == MOD else VAN_LANG
    for kind in ("item", "block"):
        n = lang.get(f"{kind}.{ns}.{p}")
        if n:
            return n
    return p.replace("_", " ").title()


# ---------------------------------------------------------------- JSON recipes

RECIPES = []      # each: {station, kind, ...}
REMOVED = {}      # vanilla item id -> [recipe file names]
OVERRIDDEN = set()  # vanilla item ids whose vanilla recipe was replaced by a different one

STATIONS = {
    "crafting_shaped": "Crafting", "crafting_shapeless": "Crafting", "campfire_cooking": "Campfire",
    "smoking": "Smoker", "smelting": "Furnace", "blasting": "Blast Furnace", "stonecutting": "Stonecutter",
}


def ingredient(v, label=None, count=1):
    """JSON ingredient (string, '#tag', list or object) -> {opts, tag, count, label}."""
    tag = None
    opts = []
    vals = v if isinstance(v, list) else [v]
    for x in vals:
        if isinstance(x, dict):
            x = ("#" + x["tag"]) if "tag" in x else x.get("item") or x.get("id")
        if not isinstance(x, str):
            continue
        if x.startswith("#"):
            tag = tag or "#" + full_id(x)
            opts += tag_members(x)
        else:
            opts.append(full_id(x))
    if not opts:
        return None
    return {"opts": list(dict.fromkeys(opts)), "tag": tag, "count": count, "label": label}


def result_of(r):
    res = r.get("result")
    if isinstance(res, str):
        return {"id": full_id(res), "count": 1}
    if isinstance(res, dict) and (res.get("id") or res.get("item")):
        return {"id": full_id(res.get("id") or res.get("item")), "count": res.get("count", 1)}
    return None


def parse_json_recipe(r, src):
    rtype = split_id(r.get("type", ""))[1]
    result = result_of(r)
    if result is None:
        warn(f"{src}: inget resultat, hoppar över")
        return None
    rec = {"station": STATIONS.get(rtype, rtype.replace("_", " ").title()), "result": result, "src": src}
    if "pattern" in r and "key" in r:
        key = {k: ingredient(v) for k, v in r["key"].items()}
        rows = [list(row.ljust(3))[:3] for row in r["pattern"]][:3]
        while len(rows) < 3:
            rows.append([" "] * 3)
        rec["kind"] = "grid"
        rec["grid"] = [[key.get(c) if c != " " else None for c in row] for row in rows]
    elif "ingredients" in r:
        rec["kind"] = "list"
        rec["ings"] = [i for i in (ingredient(x) for x in r["ingredients"]) if i]
    elif "ingredient" in r:
        rec["kind"] = "cook"
        rec["ings"] = [i for i in [ingredient(r["ingredient"])] if i]
        if "cookingtime" in r:
            rec["time"] = r["cookingtime"] / 20
    else:
        warn(f"{src}: okänt receptformat ({rtype})")
        return None
    return rec


def jar_recipe_result(name):
    path = f"data/minecraft/recipe/{name}.json"
    if path in _jar_names:
        try:
            res = result_of(json.loads(_jar.read(path)))
            if res:
                return res["id"]
        except Exception:
            pass
    return None


def load_json_recipes():
    for ns in sorted(os.listdir(os.path.join(RES, "data"))):
        for f in sorted(glob.glob(os.path.join(RES, "data", ns, "recipe", "**", "*.json"), recursive=True)):
            name = os.path.splitext(os.path.relpath(f, os.path.join(RES, "data", ns, "recipe")))[0].replace("\\", "/")
            src = f"{ns}:{name}"
            try:
                with open(f, encoding="utf-8") as fh:
                    r = json.load(fh)
            except Exception as e:
                warn(f"trasigt recept {src}: {e}")
                continue
            conds = r.get("neoforge:conditions", [])
            if any(isinstance(c, dict) and c.get("type") == "neoforge:never" for c in conds):
                item = jar_recipe_result(name) or f"minecraft:{name}"
                REMOVED.setdefault(item, []).append(src)
                continue
            rec = parse_json_recipe(r, src)
            if rec:
                RECIPES.append(rec)
                if ns == "minecraft" and rec["result"]["id"].startswith("minecraft:"):
                    OVERRIDDEN.add(rec["result"]["id"])


# ---------------------------------------------------------------- Java recipes (regex)

def strip_comments(src):
    src = re.sub(r"/\*.*?\*/", "", src, flags=re.S)
    return re.sub(r"(?m)//[^\n\"]*$", "", src)


def java_constants():
    """CONSTANT_NAME -> item id, and CONSTANT_NAME -> '#tag', from every Java file."""
    items, tags = {}, {}
    for f in glob.glob(os.path.join(JAVA, "**", "*.java"), recursive=True):
        try:
            src = strip_comments(open(f, encoding="utf-8").read())
        except Exception as e:
            warn(f"kan inte läsa {f}: {e}")
            continue
        for name, rid in re.findall(r"\b([A-Z][A-Z0-9_]*)\s*=\s*[\w.]*\(\s*\"([a-z0-9_]+)\"", src):
            items.setdefault(name, []).append(f"{MOD}:{rid}")
        for name, rid in re.findall(r"\b([A-Z][A-Z0-9_]*)\s*=\s*TagKey\.create\(\s*Registries\.ITEM\s*,\s*Identifier\.fromNamespaceAndPath\(\s*(?:\w+\.)?MODID\s*,\s*\"([a-z0-9_/]+)\"", src):
            tags[name] = f"#{MOD}:{rid}"
        for name, rid in re.findall(r"\b([A-Z][A-Z0-9_]*)\s*=\s*TagKey\.create\(\s*Registries\.ITEM\s*,\s*Identifier\.(?:withDefaultNamespace|parse)\(\s*\"([a-z0-9_:/]+)\"", src):
            tags[name] = "#" + full_id(rid)
    return items, tags


def balanced(src, start):
    """Text between the '(' at src[start] and its matching ')'."""
    depth, i = 0, start
    while i < len(src):
        c = src[i]
        if c == '"':  # skip string literals
            j = src.find('"', i + 1)
            i = (j if j > 0 else i) + 1
            continue
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
            if depth == 0:
                return src[start + 1:i]
        i += 1
    return None


def split_top(s, angle=False):
    """Split on top-level commas; angle=True also nests <generics> (not for code, where '->' has a '>')."""
    opn, cls = ("([{<", ")]}>") if angle else ("([{", ")]}")
    parts, depth, cur = [], 0, ""
    for c in s:
        if c in opn:
            depth += 1
        elif c in cls:
            depth -= 1
        if c == "," and depth == 0:
            parts.append(cur.strip())
            cur = ""
        else:
            cur += c
    if cur.strip():
        parts.append(cur.strip())
    return parts


REF_RE = re.compile(r"(?:\b([A-Za-z_]\w*)\.)?\b([A-Z][A-Z0-9_]{2,})\b(?!\s*\()")


def java_refs(arg, consts, known):
    """Item ids / '#tags' named in a Java expression (Items.X, ItemTags.X, Mechanical.X, Wildlife.X.get() ...)."""
    items, tags = consts
    out = []
    for cls, name in REF_RE.findall(arg):
        if cls == "Items" or cls == "Blocks":
            out.append("minecraft:" + name.lower())
        elif cls == "ItemTags":
            out.append("#minecraft:" + name.lower())
        elif name in tags:
            out.append(tags[name])
        elif name in items:
            cands = items[name]
            out.append(next((c for c in cands if c in known), cands[0]))
    return list(dict.fromkeys(out))


def ing_from_refs(refs, label=None, count=1):
    opts, tag = [], None
    for r in refs:
        if r.startswith("#"):
            tag = tag or r
            opts += tag_members(r)
        else:
            opts.append(r)
    if not opts:
        return None
    return {"opts": list(dict.fromkeys(opts)), "tag": tag, "count": count, "label": label, "refs": refs}


RESULT_NAMES = ("result", "output", "out", "product")
UNLOCK_NAMES = ("material", "unlock", "unlocks", "requirement", "unlockedby")
NUM_TYPES = ("int", "long", "float", "double", "short")
LABELS = {"head": ("Huvud", "Head"), "binding": ("Bindning", "Binding"), "rod": ("Skaft", "Handle"), "input": ("In", "In"),
          "shaft": ("Skaft", "Shaft"), "tip": ("Spets", "Tip"), "feather": ("Fjäder", "Fletching"),
          "fletching": ("Fjäder", "Fletching"), "item": ("Bränsle", "Fuel"), "first": "", "second": "", "third": ""}


def label_of(sv, en=None):
    """Slot label in both languages (the page picks one)."""
    return {"sv": sv, "en": sv if en is None else en} if sv else ""


def parse_java_recipes(path, station, consts, known):
    """Generic: reads each `record X(...)` header, then every `new X(...)`, mapping args by parameter name."""
    try:
        src = strip_comments(open(path, encoding="utf-8").read())
    except Exception as e:
        warn(f"kan inte läsa {path}: {e}")
        return [], []
    recipes, fuels = [], []
    for m in re.finditer(r"\brecord\s+(\w+)\s*\(", src):
        rec_name = m.group(1)
        header = balanced(src, m.end() - 1)
        if header is None:
            continue
        params = []
        for p in split_top(header, angle=True):
            bits = re.sub(r"@\w+\s*", "", p).split()
            if len(bits) >= 2:
                params.append((" ".join(bits[:-1]), bits[-1]))
        for n in re.finditer(r"\bnew\s+" + re.escape(rec_name) + r"\s*\(", src):
            body = balanced(src, n.end() - 1)
            if body is None:
                continue
            args = split_top(body)
            if len(args) != len(params):
                warn(f"{os.path.basename(path)}: new {rec_name}(...) har {len(args)} argument, väntade {len(params)}")
                continue
            try:
                result, ings, nums, last = None, [], {}, None
                lname = [pn.lower() for _, pn in params]
                res_idx = next((i for i, pn in enumerate(lname) if pn in RESULT_NAMES), None)
                for i, ((ptype, pname), arg) in enumerate(zip(params, args)):
                    low = pname.lower()
                    if ptype.split("<")[0] in NUM_TYPES:
                        num = re.search(r"-?\d+(?:\.\d+)?", arg)
                        if num:
                            nums[low] = float(num.group())
                            # a count belongs to the parameter just before it (result count or input count)
                            if low in ("count", "amount") and last is not None:
                                last["count"] = int(nums[low])
                        continue
                    if low in UNLOCK_NAMES:
                        continue
                    refs = java_refs(arg, consts, known)
                    cnt = re.search(r"new\s+ItemStack\([^,]+,\s*(\d+)\s*\)", arg)
                    cnt = int(cnt.group(1)) if cnt else 1
                    if i == res_idx:
                        if refs:
                            result = last = {"id": refs[0], "count": cnt}
                        continue
                    if not refs:
                        continue
                    lab = LABELS.get(low, pname)
                    label = label_of(*lab) if isinstance(lab, tuple) else label_of(lab)
                    if "List.of" in arg or "new " in arg and "[]" in arg:
                        for r in refs:
                            ing = ing_from_refs([r], label)
                            if ing:
                                ings.append(ing)
                    else:
                        ing = ing_from_refs(refs, label, cnt)
                        if ing:
                            ings.append(ing)
                            last = ing
                if "resultcount" in nums or "outputcount" in nums:
                    if result:
                        result["count"] = int(nums.get("resultcount") or nums.get("outputcount"))
                ticks = next((nums[k] for k in nums if k in ("ticks", "time", "cooktime", "burntime", "duration")), None)
                if result is None and "fuel" in rec_name.lower():
                    if ings:
                        fuels.append({"ing": ings[0], "time": ticks / 20 if ticks else None})
                    continue
                if result is None:
                    if res_idx is not None:
                        warn(f"{os.path.basename(path)}: okänt resultat i new {rec_name}({args[res_idx][:60]})")
                    continue
                rec = {"station": station, "result": result, "src": os.path.basename(path),
                       "kind": "slots" if station in ("Tool Station", "Fletching Table", "Leatherworking Bench", "Armor Station") else "cook", "ings": ings}
                if ticks:
                    rec["time"] = ticks / 20
                recipes.append(rec)
            except Exception as e:
                warn(f"{os.path.basename(path)}: kunde inte tolka new {rec_name}(...): {e}")
    return recipes, fuels


def parse_station_recipes(path, station, consts, known):
    """StationRecipe.of(result, count, of(item, n) | tool(item), ..., unlockedBy) calls (Fletching Table, Leatherworking Bench, Armor Station, Mold Bench)."""
    try:
        src = strip_comments(open(path, encoding="utf-8").read())
    except Exception as e:
        warn(f"kan inte läsa {path}: {e}")
        return []
    out = []
    for m in re.finditer(r"\bStationRecipe\.of\s*\(", src):
        body = balanced(src, m.end() - 1)
        if body is None:
            continue
        args = split_top(body)
        if len(args) < 4:  # result, count, 1-3 parts, unlockedBy
            continue
        try:
            res = java_refs(args[0], consts, known)
            if not res:
                warn(f"{os.path.basename(path)}: okänt resultat {args[0][:60]}")
                continue
            count = int(re.search(r"\d+", args[1]).group())
            ings = []
            for part in args[2:-1]:
                is_tool = re.match(r"\s*tool\s*\(", part) is not None
                n = re.search(r",\s*(\d+)\s*\)\s*$", part)
                ing = ing_from_refs(java_refs(part, consts, known), label_of("Verktyg", "Tool") if is_tool else "", int(n.group(1)) if n else 1)
                if ing:
                    ings.append(ing)
            out.append({"station": station, "result": {"id": res[0], "count": count}, "src": os.path.basename(path),
                        "kind": "slots", "ings": ings})
        except Exception as e:
            warn(f"{os.path.basename(path)}: kunde inte tolka StationRecipe.of(...): {e}")
    return out


# ---------------------------------------------------------------- categories

CATS = [
    ("tools", "Verktyg", "Tools"), ("materials", "Material", "Materials"), ("food", "Mat", "Food"), ("blocks", "Block", "Blocks"),
    ("multiblocks", "Multiblock", "Multiblocks"), ("wildlife", "Från djur", "From animals"), ("foraging", "Plocka", "Foraging"),
    ("changed", "Ändrat i vanilla", "Changed in vanilla"), ("removed", "Borttaget från vanilla", "Removed from vanilla"),
    ("vanilla", "Vanilla i recept", "Vanilla in recipes"), ("creatures", "Varelser", "Creatures"),
    ("vehicles", "Fordon", "Vehicles"), ("structures", "Strukturer", "Structures"),
]
# creature sub-tabs: (id, sv, en); every creature lands in exactly one (see creature_sub)
SUBS = {"creatures": [("friendly", "Snälla", "Friendly"), ("neutral", "Försvarar sig", "Neutral"),
                      ("dangerous", "Farliga", "Dangerous"), ("spirits", "Andar", "Spirits"), ("people", "Folk", "People")]}
SPIRITS = set("huldra will_o_wisp jungle_spirit_mask tomte nacken dune_wraith mountain_watcher".split())
PEOPLE = {"tribesperson", "miner"}
# hunt or poison you (all Predator subclasses are listed here too)
DANGEROUS = set("""grey_wolf cave_lion lynx cave_hyena gloson cheetah spotted_hyena leopard tiger puma snow_leopard siberian_tiger
brown_bear cave_bear polar_bear wolverine giant_centipede troll lindworm cavern_spider mushroom_man bog_body frost_giant elkwight
adder sand_viper rattlesnake python saltwater_crocodile desert_scorpion monitor_lizard vittra mosquito_swarm""".split())
# fight back when hurt or provoked
NEUTRAL = set("""red_deer wild_boar aurochs moose badger woolly_rhino steppe_bison wisent musk_ox water_buffalo walrus mute_swan
giant_deer wild_horse mouflon ibex bighorn_sheep chamois saiga woolly_mammoth reindeer pike""".split())


# guide steps (English titles) on the straight track from nothing to a Steel Ingot
STEEL_PATH = {"Fibre and twine", "Flint, rocks and sticks", "The flint tools", "Felling trees and getting firewood",
              "Shafts and stone heads", "Tool Station and stone tools", "Fire", "Clay Kiln", "Mold Bench and Crucible",
              "Finding ore", "Crushing and washing", "Heat: Bellows", "Melting and casting", "Copper tools",
              "Tin and alloying", "Bronze tools and weapons", "Bog iron", "Bloomery and wrought iron",
              "Roasting and flux", "Forging", "Charcoal clamp", "Steel"}


def creature_sub(eid):
    if eid in PEOPLE:
        return "people"
    if eid in SPIRITS:
        return "spirits"
    if eid in DANGEROUS:
        return "dangerous"
    return "neutral" if eid in NEUTRAL else "friendly"


TOOL_TAGS = ("axes", "pickaxes", "shovels", "hoes", "swords", "spears")


def guess_category(item_id, is_block, tool_ids):
    p = split_id(item_id)[1]
    if re.search(r"scraps$|^cooked_|^roasted_|burnt_food", p):
        return "food"
    if re.search(r"berr|bush|chanterelle|porcini|morel|mushroom|agaric|puffball", p):
        return "foraging"
    if is_block:
        return "blocks"
    if item_id in tool_ids or re.search(r"pickaxe$|_axe$|shovel$|_hoe$|knife$|spear$|bow$|fishing_rod$|hook_rod$|fire_drill$|basket$|arrow$", p):
        return "tools"
    if re.search(r"hide|pelt|sinew|antler|lard|tusk|horn|bear_|wool_thread|^whole_|fish_bones|feather|claw|_fat$", p):
        return "wildlife"
    return "materials"


# ---------------------------------------------------------------- creatures and structures (worldgen)

def biome_text(b, en=False):
    """Biome filter of a biome modifier as readable text (Swedish, or English with en=True)."""
    if isinstance(b, dict):
        vals = b.get("values") or b.get("biomes") or []
        return ", ".join(biome_text(v, en) for v in (vals if isinstance(vals, list) else [vals]))
    if isinstance(b, list):
        return ", ".join(biome_text(v, en) for v in b)
    b = str(b)
    if b.startswith("#"):
        return ("all " if en else "alla ") + b.split(":")[-1].removeprefix("is_").replace("_", " ")
    return b.split(":")[-1].replace("_", " ")


def biome_modifiers():
    folder = os.path.join(RES, "data", MOD, "neoforge", "biome_modifier")
    out = []
    for f in sorted(glob.glob(os.path.join(folder, "*.json"))):
        try:
            with open(f, encoding="utf-8") as fh:
                out.append(json.load(fh))
        except Exception as e:
            warn(f"kan inte läsa {os.path.basename(f)}: {e}")
    return out


def worldgen_entries(notes):
    """Mod creatures (entities with a spawn egg) and structures (custom Java features), with where they appear."""
    mods = biome_modifiers()
    out = []
    for key, name in MOD_LANG.items():
        m = re.match(r"entity\.mechanical\.([a-z0-9_]+)$", key)
        if not m or f"item.mechanical.{m.group(1)}_spawn_egg" not in MOD_LANG:
            continue  # carcasses, falling trees ... have no egg
        eid = m.group(1)
        where, where_en = [], []
        for bm in mods:
            if bm.get("type") != "neoforge:add_spawns":
                continue
            spawners = bm.get("spawners", [])
            for sp in spawners if isinstance(spawners, list) else [spawners]:
                if sp.get("type") == f"{MOD}:{eid}":
                    where.append(f"{biome_text(bm.get('biomes'))} (vikt {sp.get('weight', '?')})")
                    where_en.append(f"{biome_text(bm.get('biomes'), True)} (weight {sp.get('weight', '?')})")
        e = {"id": f"entity:{eid}", "name": name, "cats": ["creatures"], "kind": "entity",
             "info": {"sv": "; ".join(where) if where else "Spawnar inte av sig själv (strukturer, ritualer eller spawn egg).",
                      "en": "; ".join(where_en) if where_en else "Does not spawn on its own (structures, rituals or spawn egg)."}}
        e["img"] = picture(f"{MOD}:{eid}_spawn_egg")
        out.append(e)
    feature_dir = os.path.join(RES, "data", MOD, "worldgen", "feature")
    for f in sorted(glob.glob(os.path.join(feature_dir, "*.json"))):
        name = os.path.basename(f)[:-5]
        try:
            with open(f, encoding="utf-8") as fh:
                ftype = json.load(fh).get("type", "")
        except Exception:
            continue
        if not ftype.startswith(MOD + ":"):
            continue  # plain block/tree features (bushes, trees) are not structures
        placed = read_json(f"data/{MOD}/worldgen/placed_feature/{name}.json") or {}
        rarity = next((pm.get("chance") for pm in placed.get("placement", []) if pm.get("type") == "minecraft:rarity_filter"), None)
        feats = [bm for bm in mods if bm.get("type") == "neoforge:add_features" and f"{MOD}:{name}" in json.dumps(bm.get("features"))]
        info = {"sv": ", ".join(biome_text(bm.get("biomes")) for bm in feats) or "okänd plats",
                "en": ", ".join(biome_text(bm.get("biomes"), True) for bm in feats) or "unknown place"}
        if rarity:
            info["sv"] += f"; ungefär 1 på {rarity} chunks"
            info["en"] += f"; about 1 in {rarity} chunks"
        n = notes.get(f"structure:{name}", {})
        e = {"id": f"structure:{name}", "name": n.get("name") or name.replace("_", " ").title(), "cats": ["structures"],
             "kind": "structure", "info": info}
        if n.get("icon"):
            e["img"] = picture(n["icon"])
        out.append(e)
    # real structures (worldgen/structure + structure_set), e.g. the Ancient Oak
    for f in sorted(glob.glob(os.path.join(RES, "data", MOD, "worldgen", "structure", "*.json"))):
        name = os.path.basename(f)[:-5]
        st = read_json(f"data/{MOD}/worldgen/structure/{name}.json") or {}
        sset = read_json(f"data/{MOD}/worldgen/structure_set/{name}.json") or {}
        info = {"sv": biome_text(st.get("biomes", "?")), "en": biome_text(st.get("biomes", "?"), True)}
        spacing = (sset.get("placement") or {}).get("spacing")
        if spacing:
            info["sv"] += f"; en chans per {spacing}×{spacing} chunks"
            info["en"] += f"; one chance per {spacing}×{spacing} chunks"
        n = notes.get(f"structure:{name}", {})
        e = {"id": f"structure:{name}", "name": n.get("name") or name.replace("_", " ").title(), "cats": ["structures"],
             "kind": "structure", "info": info}
        if n.get("icon"):
            e["img"] = picture(n["icon"])
        out.append(e)
    return out


# ---------------------------------------------------------------- 3D models (registry_models.py)

MODELS = None


def add_models(entries, ids, notes):
    """3D views: every entity with an exported model (variants = its looks), every mod block, the Smelting Furnace."""
    global MODELS
    try:
        MODELS = registry_models.Models(sys.modules[__name__], use_gradle="--no-gradle" not in sys.argv)
    except Exception as e:
        warn(f"3D-modellerna kunde inte laddas: {e}")
        return
    for ent in MODELS.entities():
        if not ent["variants"]:
            continue
        eid = "entity:" + ent["id"]
        if eid not in entries and not ent["vanilla"]:  # field named apart from the lang id (BUSTARD -> great_bustard)
            alt = [k for k in entries if k.startswith("entity:") and k.endswith("_" + ent["id"])]
            if len(alt) == 1:
                eid = alt[0]
        e = entries.get(eid)
        if e is None:
            n = len(ent["variants"])
            e = entries[eid] = {"id": eid, "name": ent["name"], "kind": "entity",
                                "cats": ["creatures" if ent["creature"] else "vehicles"]}
            if ent["vanilla"]:
                e["info"] = {"sv": f"Vanilla-mob med modens utseenden ({n} varianter).",
                             "en": f"Vanilla mob with the mod's looks ({n} variants)."}
        e["m3d"] = ent["variants"]
        e["img"] = ent["variants"][0]["img"]
    for rid, b in MODELS.blocks([r for r, kinds in ids.items() if "block" in kinds]).items():
        e = entries.get(rid)
        if e is None:
            continue
        if b["thumb"]:
            e["img"] = b["img"]
        e["m3d"] = [{"label": "", "geo": b["geo"], "img": b["img"] or e.get("img")}]
        if b["multi"] and "multiblocks" not in e["cats"]:
            e["cats"].append("multiblocks")
    gk, ik = MODELS.smelting_furnace()
    if gk:
        mid = "multiblock:smelting_furnace"
        entries[mid] = {"id": mid, "name": MOD_LANG.get("container.mechanical.smelting_furnace", "Smelting Furnace"),
                        "kind": "multiblock", "cats": ["multiblocks"], "img": ik,
                        "m3d": [{"label": "", "geo": gk, "img": ik}],
                        "info": {"sv": "3×3×3: 24 Furnace Bricks, en Furnace Chute mitt på taket och en Furnace Tap mitt i nedersta raden fram; bara mittblocket är tomt. Munstyckshålen visas när ugnen är hel.",
                                 "en": "3×3×3: 24 Furnace Bricks, a Furnace Chute in the middle of the roof and a Furnace Tap in the middle of the bottom front row; only the middle block is empty. The tuyere holes show once it is complete."}}

    gk, ik = MODELS.bloomery()
    if gk:
        mid = "multiblock:bloomery"
        entries[mid] = {"id": mid, "name": MOD_LANG.get("container.mechanical.bloomery", "Bloomery"),
                        "kind": "multiblock", "cats": ["multiblocks"], "img": ik,
                        "m3d": [{"label": "", "geo": gk, "img": ik}],
                        "info": {"sv": "1×1×3: en Bloomery Hearth längst ner, två Bloomery Stacks ovanpå och toppen öppen. Bälgen blåser in i härden.",
                                 "en": "1×1×3: a Bloomery Hearth at the bottom, two Bloomery Stacks on it and the top left open. Bellows blow into the hearth."}}


# ---------------------------------------------------------------- main

def main():
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass
    try:
        with open(NOTES, encoding="utf-8") as f:
            notes_raw = json.load(f)
    except FileNotFoundError:
        notes_raw = {}
        warn("docs/registry_notes.json saknas")
    except Exception as e:
        notes_raw = {}
        warn(f"docs/registry_notes.json är trasig: {e}")
    notes = {}
    for k, v in notes_raw.items():
        if k.startswith("_"):
            continue
        notes[k if ":" in k else f"{MOD}:{k}"] = {"text": v} if isinstance(v, str) else v
    try:
        with open(NOTES_EN, encoding="utf-8") as f:
            notes_en_raw = json.load(f)
    except FileNotFoundError:
        notes_en_raw = None
        warn("docs/registry_notes_en.json saknas: engelska sidan visar de svenska anteckningarna")
    except Exception as e:
        notes_en_raw = None
        warn(f"docs/registry_notes_en.json är trasig: {e}")
    notes_en = {}
    for k, v in (notes_en_raw or {}).items():
        if not k.startswith("_"):
            notes_en[k if ":" in k else f"{MOD}:{k}"] = {"text": v} if isinstance(v, str) else v
    if notes_en_raw is not None:
        untranslated = [k for k, n in notes.items() if n.get("text") and not (notes_en.get(k) or {}).get("text")]
        if untranslated:
            warn(f"{len(untranslated)} anteckningar saknar engelsk text (visar svenska): " + ", ".join(k.removeprefix(MOD + ":") for k in untranslated))

    # Mod items and blocks from the lang file (an item and a block with the same id are one entry).
    ids, eggs = {}, 0
    for key in MOD_LANG:
        m = re.match(r"(item|block)\.mechanical\.([a-z0-9_]+)$", key)
        if not m:
            continue
        if m.group(2).endswith("_spawn_egg"):
            eggs += 1
            continue
        rid = f"{MOD}:{m.group(2)}"
        ids.setdefault(rid, set()).add(m.group(1))
    known = set(ids)

    load_json_recipes()
    consts = java_constants()
    fuels = []
    for path, station in [(os.path.join(JAVA, "ToolStationRecipes.java"), "Tool Station"),
                          (os.path.join(JAVA, "KilnBlockEntity.java"), "Clay Kiln"),
                          (os.path.join(JAVA, "BloomeryBlockEntity.java"), "Bloomery")]:
        if not os.path.isfile(path):
            warn(f"saknas: {os.path.relpath(path, ROOT)}")
            continue
        recs, fl = parse_java_recipes(path, station, consts, known)
        if not recs and not fl and station != "Fletching Table":
            warn(f"inga recept hittades i {os.path.basename(path)}")
        RECIPES.extend(recs)
        fuels.extend(fl)

    for fname, station in (("FletchingRecipes.java", "Fletching Table"), ("LeatherworkingRecipes.java", "Leatherworking Bench"), ("ArmorStationRecipes.java", "Armor Station"),
                          ("MoldBench.java", "Mold Bench")):
        path = os.path.join(JAVA, fname)
        if os.path.isfile(path):
            recs = parse_station_recipes(path, station, consts, known)
            if not recs:
                warn(f"inga recept hittades i {fname}")
            RECIPES.extend(recs)

    tool_ids = set()
    for t in TOOL_TAGS:
        tool_ids.update(tag_members(f"#minecraft:{t}"))

    # Every id that shows up anywhere gets an entry so recipe slots are always clickable.
    def ing_ids(rec):
        ings = rec.get("ings", []) + [c for row in rec.get("grid", []) for c in row if c]
        return ings

    referenced = set()
    for rec in RECIPES:
        referenced.add(rec["result"]["id"])
        for ing in ing_ids(rec):
            referenced.update(ing["opts"])
    for f in fuels:
        referenced.update(f["ing"]["opts"])

    entries = {}

    def add(rid, cats):
        e = entries.get(rid)
        if e is None:
            e = entries[rid] = {"id": rid, "name": name_of(rid), "cats": []}
        for c in cats:
            if c not in e["cats"]:
                e["cats"].append(c)
        return e

    for rid in ids:
        add(rid, [guess_category(rid, "block" in ids[rid], tool_ids)])
    for rid, n in notes.items():
        if rid.startswith(("entity:", "structure:")):
            continue  # worldgen entries, added below
        if n.get("vanilla") or not rid.startswith(MOD + ":"):
            add(rid, ["changed"])
    for rid in OVERRIDDEN:
        add(rid, ["changed"])
    for rid in REMOVED:
        add(rid, ["removed"])
    for rid in referenced:
        if rid not in entries:
            add(rid, ["vanilla" if not rid.startswith(MOD + ":") else "materials"])
    for rid, n in notes.items():
        if rid in entries:
            e = entries[rid]
            if n.get("category"):
                cats = n["category"] if isinstance(n["category"], list) else [n["category"]]
                e["cats"] = cats + [c for c in e["cats"] if c in ("changed", "removed")]
                e["cats"] = list(dict.fromkeys(e["cats"]))
            if n.get("name"):
                e["name"] = n["name"]
            if n.get("text"):
                e["note"] = n["text"]
            en = notes_en.get(rid, {})
            if en.get("text"):
                e["note_en"] = en["text"]
            if en.get("name"):
                e["name_en"] = en["name"]
    for rid, srcs in REMOVED.items():
        entries[rid]["removedRecipes"] = srcs

    for f in fuels:
        for rid in f["ing"]["opts"]:
            if rid in entries and f["time"]:
                entries[rid].setdefault("fuel", f["time"])

    for e in entries.values():
        e["img"] = picture(e["id"])
    for e in worldgen_entries(notes):
        entries[e["id"]] = e
    add_models(entries, ids, notes)
    for e in entries.values():
        if e.get("kind") == "entity" and "creatures" in e["cats"]:
            e["sub"] = creature_sub(e["id"].split(":")[1])
    for e in entries.values():
        if e.get("kind"):
            n, en = notes.get(e["id"], {}), notes_en.get(e["id"], {})
            if n.get("text"):
                e["note"] = n["text"]
            if n.get("name"):
                e["name"] = n["name"]
            if en.get("text"):
                e["note_en"] = en["text"]
            if en.get("name"):
                e["name_en"] = en["name"]
    for rec in RECIPES:  # pictures for tag members shown in slots are only needed for the first option
        for ing in ing_ids(rec):
            picture(ing["opts"][0])

    guide = []
    try:
        with open(GUIDE, encoding="utf-8") as f:
            guide = json.load(f)
    except FileNotFoundError:
        warn("docs/progression.json saknas: spelguiden blir tom")
    except Exception as e:
        warn(f"docs/progression.json är trasig: {e}")
    for ch in guide:
        for st in ch.get("steps", []):
            st["path"] = st["title"]["en"] in STEEL_PATH
            st["items"] = [r if ":" in r else f"{MOD}:{r}" for r in st.get("items", [])]
            refs = list(st["items"])
            for txt in (st.get("text") or {}).values():
                refs += re.findall(r"\[\[([a-z0-9_:]+)\]\]", txt)
            for r in refs:
                r = r if ":" in r else f"{MOD}:{r}"
                if r not in entries and not picture(r):
                    warn(f"progression.json: okänt id {r}")

    data = {
        "guide": guide,
        "items": sorted(entries.values(), key=lambda e: e["name"].lower()),
        "recipes": RECIPES,
        "fuels": fuels,
        "cats": CATS,
        "subs": SUBS,
        "images": IMAGES,
        # 3D geometry is ~10x smaller gzipped; the page unpacks it on first 3D view (keeps the file under GitHub's 100 MB)
        "geo": base64.b64encode(gzip.compress(json.dumps(MODELS.geo if MODELS else {}, separators=(",", ":")).encode(), mtime=0)).decode("ascii"),
    }
    html = TEMPLATE.replace("/*DATA*/null", json.dumps(data, ensure_ascii=False, separators=(",", ":")).replace("</", "<\\/"))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        f.write(html)

    mod_count = sum(1 for e in entries.values() if e["id"].startswith(MOD + ":"))
    by_station = {}
    for r in RECIPES:
        by_station[r["station"]] = by_station.get(r["station"], 0) + 1
    print(f"Skrev {os.path.relpath(OUT, ROOT)} ({os.path.getsize(OUT) / 1024:.0f} KB)")
    if os.path.getsize(OUT) > 90 * 1024 * 1024:
        warn("registry.html är över 90 MB, GitHub vägrar filer över 100 MB")
    print(f"  {mod_count} mod-items/block (+{eggs} spawn eggs överhoppade), {len(entries) - mod_count} vanilla-poster")
    print(f"  {len(RECIPES)} recept: " + ", ".join(f"{k} {v}" for k, v in sorted(by_station.items())))
    print(f"  {len(fuels)} bränslen, {len(REMOVED)} borttagna vanilla-items, {len(IMAGES)} bilder")
    missing = sorted(rid for rid in ids if rid not in notes)
    if missing:
        print(f"  {len(missing)} mod-items utan anteckning: " + ", ".join(m.split(':')[1] for m in missing))
    if WARN:
        print(f"  {len(WARN)} varningar:")
        for w in WARN:
            print("   - " + w)


TEMPLATE = r"""<!doctype html>
<html lang="sv">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Mechanical register</title>
<style>
:root{--bg:#f6f5f2;--panel:#fff;--ink:#1d1d1f;--mute:#6b6b70;--line:#e3e1dc;--slot:#ecebe7;--accent:#2f7d4f;--chip:#fff;--shadow:0 1px 2px rgba(0,0,0,.06),0 4px 16px rgba(0,0,0,.05)}
@media (prefers-color-scheme:dark){:root{--bg:#141517;--panel:#1d1f22;--ink:#ececee;--mute:#9a9ca3;--line:#2c2f33;--slot:#26292d;--accent:#5fbf86;--chip:#1d1f22;--shadow:0 1px 2px rgba(0,0,0,.4)}}
*{box-sizing:border-box}
html,body{margin:0;background:var(--bg);color:var(--ink);font:15px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
img{image-rendering:pixelated;image-rendering:crisp-edges}
a{color:inherit}
header{position:sticky;top:0;z-index:5;background:color-mix(in srgb,var(--bg) 92%,transparent);backdrop-filter:blur(8px);border-bottom:1px solid var(--line);padding:14px 16px 10px}
.top{display:flex;gap:12px;align-items:center;margin:0 auto}
h1{font-size:18px;margin:0;white-space:nowrap;letter-spacing:-.01em}
h1 span{color:var(--mute);font-weight:400}
#q{flex:1;min-width:0;font:inherit;padding:9px 12px;border-radius:10px;border:1px solid var(--line);background:var(--panel);color:var(--ink);outline:none}
#q:focus{border-color:var(--accent)}
.chips{display:flex;gap:6px;overflow-x:auto;margin:10px auto 0;padding-bottom:2px;scrollbar-width:none}
.chip{flex:none;border:1px solid var(--line);background:var(--chip);color:var(--ink);border-radius:999px;padding:4px 11px;font:inherit;font-size:13px;cursor:pointer}
.chip[aria-pressed=true]{background:var(--accent);border-color:var(--accent);color:#fff}
.chip small{opacity:.7;margin-left:4px}
main{margin:0 auto;padding:16px;display:grid;grid-template-columns:1fr;gap:16px}
@media (min-width:980px){main.open{grid-template-columns:1fr 440px}}
#grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(116px,1fr));gap:10px;align-content:start}
.card{display:flex;flex-direction:column;align-items:center;gap:6px;text-decoration:none;background:var(--panel);border:1px solid var(--line);border-radius:12px;padding:12px 8px 10px;text-align:center;font-size:13px;line-height:1.25;box-shadow:var(--shadow);transition:transform .08s}
.card:hover{transform:translateY(-1px);border-color:var(--accent)}
.card.sel{outline:2px solid var(--accent)}
.card img,.ph{width:48px;height:48px}
.ph{display:grid;place-items:center;border-radius:8px;background:var(--slot);color:var(--mute);font-weight:600}
.empty{color:var(--mute);padding:40px 0;text-align:center;grid-column:1/-1}
#detail{display:none;background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:18px;box-shadow:var(--shadow);align-self:start;position:sticky;top:120px;max-height:calc(100vh - 136px);overflow:auto}
main.open #detail{display:block}
@media (max-width:979px){#detail{position:fixed;inset:0;top:0;max-height:none;border-radius:0;z-index:10;border:0}}
.dh{display:flex;gap:14px;align-items:center}
.dh img,.dh .ph{width:80px;height:80px;flex:none;background:var(--slot);border-radius:12px;padding:8px}
.dh h2{margin:0;font-size:20px;line-height:1.2}
.id{font:12px ui-monospace,Consolas,monospace;color:var(--mute);user-select:all}
.tags{display:flex;gap:4px;flex-wrap:wrap;margin-top:4px}
.tag{font-size:11px;padding:1px 7px;border-radius:999px;background:var(--slot);color:var(--mute)}
#close{margin-left:auto;align-self:flex-start;border:0;background:var(--slot);color:var(--ink);border-radius:8px;width:32px;height:32px;font-size:18px;cursor:pointer;flex:none}
h3{font-size:12px;text-transform:uppercase;letter-spacing:.06em;color:var(--mute);margin:20px 0 8px}
.note p{margin:0 0 8px}
.note a{color:var(--accent);text-decoration:none;font-weight:500}
.rec{border:1px solid var(--line);border-radius:12px;padding:12px;margin-bottom:10px}
.st{display:flex;justify-content:space-between;font-size:12px;color:var(--mute);margin-bottom:10px}
.st b{color:var(--ink);font-weight:600}
.row{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
.g3{display:grid;grid-template-columns:repeat(3,44px);gap:3px}
.line{display:flex;gap:6px;flex-wrap:wrap}
.slot{position:relative;display:grid;place-items:center;width:44px;height:44px;background:var(--slot);border-radius:7px;text-decoration:none}
.slot img{width:32px;height:32px}
.slot .ph{width:32px;height:32px;font-size:12px;background:none}
.slot i{position:absolute;right:3px;bottom:0;font-style:normal;font-size:12px;font-weight:700;text-shadow:0 0 3px var(--panel),0 0 3px var(--panel)}
.slot.tagged::after{content:"#";position:absolute;left:4px;top:1px;font-size:10px;color:var(--accent);font-weight:700}
a.slot:hover{outline:2px solid var(--accent)}
.lab{display:flex;flex-direction:column;align-items:center;gap:2px;font-size:11px;color:var(--mute)}
.arrow{font-size:22px;color:var(--mute)}
.out{width:52px;height:52px}
.out img{width:40px;height:40px}
.uses{display:flex;flex-wrap:wrap;gap:6px}
.use{display:flex;align-items:center;gap:6px;padding:4px 10px 4px 4px;border:1px solid var(--line);border-radius:999px;text-decoration:none;font-size:13px}
.use img,.use .ph{width:24px;height:24px;font-size:10px}
.use:hover{border-color:var(--accent)}
.muted{color:var(--mute);font-size:14px}
table{border-collapse:collapse;width:100%;font-size:14px}
td{padding:4px 6px;border-top:1px solid var(--line)}
td a{display:flex;align-items:center;gap:6px;text-decoration:none}
td img{width:24px;height:24px}
.lang{display:flex;flex:none;border:1px solid var(--line);border-radius:10px;overflow:hidden;background:var(--panel)}
.lang button{border:0;background:none;color:var(--ink);font:inherit;font-size:13px;font-weight:600;padding:8px 12px;cursor:pointer}
.lang button[aria-pressed=true]{background:var(--accent);color:#fff}
.m3d{position:relative;margin-top:14px;background:var(--slot);border-radius:12px;aspect-ratio:1/1;max-height:400px;display:grid;place-items:center;overflow:hidden}
.m3d img{width:70%;height:70%;object-fit:contain}
.m3d canvas{position:absolute;inset:0;width:100%;height:100%;touch-action:none;cursor:grab}
.m3d canvas:active{cursor:grabbing}
.hint{font-size:12px;color:var(--mute);margin:6px 0 0}
.vars{display:flex;flex-wrap:wrap;gap:6px;margin-top:8px}
#tabs{display:flex;gap:4px;margin-bottom:10px}
#tabs button{border:0;background:none;color:var(--mute);font:inherit;font-size:14px;font-weight:600;padding:6px 12px;border-radius:8px;cursor:pointer}
#tabs button[aria-selected=true]{background:var(--panel);color:var(--ink);box-shadow:var(--shadow)}
#guide{padding:16px 16px 32px;max-width:900px;margin:0 auto}
#guide h2{scroll-margin-top:110px;font-size:24px;margin:28px 0 6px}
#guide .intro{color:var(--mute)}
#guide nav{display:flex;flex-wrap:wrap;gap:6px;margin:12px 0}
.step{background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:16px 18px;margin:12px 0;box-shadow:var(--shadow)}
.step h3{margin:0 0 10px;font-size:16px;text-transform:none;letter-spacing:0;color:var(--ink)}
.step h3 span{color:var(--accent);margin-right:8px}
.step .uses{margin-bottom:10px}
.qtabs{display:flex;gap:6px;flex-wrap:wrap;margin:6px 0}
.qmap{position:relative;margin:14px auto;max-width:100%}
.qmap svg{position:absolute;inset:0}
.qmap line{stroke:var(--line);stroke-width:5}.qmap line.ld{stroke:var(--accent)}
.qn{position:absolute;width:64px;height:64px;border-radius:12px;border:3px solid var(--line);background:var(--panel);cursor:pointer;padding:6px;display:flex;align-items:center;justify-content:center}
.qn img{max-width:100%;max-height:100%;image-rendering:pixelated}
.qn.open{border-color:#d9a21b;box-shadow:0 0 10px #d9a21b88}.qn.done{border-color:var(--accent);background:color-mix(in srgb,var(--accent) 18%,var(--panel))}.qn.lock{opacity:.5;filter:grayscale(.7)}
.qn.on{outline:3px solid var(--ink);outline-offset:2px}
body.g .chips,body.g #subs,body.g #q,body.g main,body.g #sum{display:none}
body:not(.g) #guide{display:none}
footer{margin:0 auto;padding:0 16px 24px;color:var(--mute);font-size:13px}
@media (max-width:600px){.top{flex-wrap:wrap}h1{order:1}.lang{order:2;margin-left:auto}#q{order:3;flex-basis:100%}}
</style>
</head>
<body>
<header>
  <div id="tabs" role="tablist"><button role="tab" data-t="reg"></button><button role="tab" data-t="guide"></button></div>
  <div class="top"><h1>Mechanical <span id="h1s">register</span></h1><input id="q" type="search" autocomplete="off"><div class="lang" role="group" aria-label="Språk / Language"><button data-l="sv">Svenska</button><button data-l="en">English</button></div></div>
  <div class="chips" id="chips"></div>
  <div class="chips" id="subs" hidden></div>
</header>
<main id="main"><section id="grid" aria-live="polite"></section><aside id="detail"></aside></main>
<footer id="sum"></footer>
<section id="guide"></section>
<script>
const D=/*DATA*/null;
const L={
sv:{reg:"register",search:"Sök item, block eller mob…",all:"Alla",none:"Inget hittades.",desc:"Beskrivning",spawn:"Var den spawnar",where:"Var den finns",removed:"Borttaget från vanilla",removedTxt:"Vanilla-receptet är borttaget",fuel:"Bränsle",burns:"Brinner i {t} i en",fuelKiln:"Bränsle i Clay Kiln",made:"Så tillverkas det",norec:"Inget recept.",used:"Används i",show:"Visa recepten",or:"eller",close:"Stäng",heat:"värme",shapeless:"formlöst",hint:"Dra för att rotera, scrolla för att zooma",offline:"3D-visaren behöver internet (three.js från cdnjs). Bilden är förrenderad.",allSteps:"Alla steg",complete:"Markera som klar",undo:"Klar (ångra)",questIntro:"Klara stegen i ordning, som quests. Klicka på en ruta för detaljer. Dina bockar sparas i webbläsaren.",steelPath:"Spåret till Steel Ingot",tabReg:"Register",tabGuide:"Spelguide",guideIntro:"Så tar du dig framåt i spelet, steg för steg. Klicka på ett item för recept och detaljer i registret.",summary:"{i} items och block · {r} recept · {c} varelser · {m} 3D-modeller",build:"Så byggs den"},
en:{reg:"registry",search:"Search items, blocks or mobs…",all:"All",none:"Nothing found.",desc:"Description",spawn:"Where it spawns",where:"Where to find it",removed:"Removed from vanilla",removedTxt:"The vanilla recipe is removed",fuel:"Fuel",burns:"Burns for {t} in a",fuelKiln:"Fuel in the Clay Kiln",made:"How it is made",norec:"No recipe.",used:"Used in",show:"Show the recipes",or:"or",close:"Close",heat:"heat",shapeless:"shapeless",hint:"Drag to rotate, scroll to zoom",offline:"The 3D viewer needs internet (three.js from cdnjs). The picture is pre-rendered.",allSteps:"All steps",complete:"Mark complete",undo:"Done (undo)",questIntro:"Complete the steps in order, like quests. Click a node for details. Your ticks are saved in this browser.",steelPath:"Path to Steel Ingot",tabReg:"Registry",tabGuide:"Guide",guideIntro:"How to progress through the game, step by step. Click an item for its recipes and details in the registry.",summary:"{i} items and blocks · {r} recipes · {c} creatures · {m} 3D models",build:"How to build it"}};
let lang="sv";try{const s=new URLSearchParams(location.search).get("lang")||localStorage.getItem("mreg-lang");if(s==="en"||s==="sv")lang=s}catch(e){}
const t=k=>L[lang][k]??L.sv[k];
const T=x=>x&&typeof x==="object"?(x[lang]??x.sv):(x||"");
const byId=Object.fromEntries(D.items.map(i=>[i.id,i]));
const catName=c=>{const x=D.cats.find(k=>k[0]===c);return x?(lang==="en"?x[2]:x[1]):c};
const esc=s=>String(s).replace(/[&<>"]/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;"}[c]));
const iname=i=>lang==="en"&&i.name_en||i.name;
const nm=id=>(byId[id]&&iname(byId[id]))||id.split(":")[1].replace(/_/g," ");
const pic=(id,cls="")=>{const k=(byId[id]&&byId[id].img)||(D.images[id]?id:null);return k?`<img src="${D.images[k]}" alt="" class="${cls}" loading="lazy">`:`<span class="ph ${cls}">${esc(nm(id)[0]||"?")}</span>`};
const allIngs=r=>(r.ings||[]).concat((r.grid||[]).flat().filter(Boolean));
const makes={},uses={};
D.recipes.forEach((r,i)=>{(makes[r.result.id]??=[]).push(i);new Set(allIngs(r).flatMap(g=>g.opts)).forEach(id=>(uses[id]??=[]).push(i))});
let cat="all",sub="",sel=null;
const chips=document.getElementById("chips"),grid=document.getElementById("grid"),q=document.getElementById("q"),det=document.getElementById("detail"),main=document.getElementById("main");
const inAll=i=>!i.cats.every(x=>x==="vanilla"||x==="removed");
const count=c=>D.items.filter(i=>c==="all"?inAll(i):i.cats.includes(c)).length;
function drawChips(){chips.innerHTML=[["all"],...D.cats].filter(([c])=>count(c)).map(([c])=>`<button class="chip" data-c="${c}" aria-pressed="${c===cat}">${esc(c==="all"?t("all"):catName(c))}<small>${count(c)}</small></button>`).join("")}
chips.onclick=e=>{const b=e.target.closest(".chip");if(b){cat=b.dataset.c;sub="";drawChips();drawGrid()}};
const subs=document.getElementById("subs");
const subName=x=>lang==="en"?x[2]:x[1];
function drawSubs(){
  const L=D.subs[cat]||[];subs.hidden=!L.length;
  subs.innerHTML=L.length?[["","",t("all")],...L].map(x=>{const n=D.items.filter(i=>i.cats.includes(cat)&&(!x[0]||i.sub===x[0])).length;return n?`<button class="chip" data-s="${x[0]}" aria-pressed="${x[0]===sub}">${esc(x[0]?subName(x):x[2])}<small>${n}</small></button>`:""}).join(""):"";
}
subs.onclick=e=>{const b=e.target.closest(".chip");if(b){sub=b.dataset.s;drawSubs();drawGrid()}};
function drawGrid(){
  const s=q.value.trim().toLowerCase();
  drawSubs();
  const list=D.items.filter(i=>(cat==="all"?(s||inAll(i)):i.cats.includes(cat)&&(!sub||i.sub===sub))&&(!s||iname(i).toLowerCase().includes(s)||i.name.toLowerCase().includes(s)||i.id.includes(s)));
  grid.innerHTML=list.length?list.map(i=>`<a class="card${i.id===sel?" sel":""}" href="#${i.id}">${pic(i.id)}<span>${esc(iname(i))}</span></a>`).join(""):`<p class="empty">${t("none")}</p>`;
}
q.oninput=drawGrid;
function slot(g,cls=""){
  if(!g)return `<span class="slot ${cls}"></span>`;
  const id=g.opts[0],alt=g.opts.length>1?" ("+t("or")+" "+g.opts.slice(1,6).map(nm).join(", ")+(g.opts.length>6?" …":"")+")":"";
  return `<a class="slot ${cls}${g.tag?" tagged":""}" href="#${id}" title="${esc((g.tag?g.tag+": ":"")+nm(id)+alt)}">${pic(id)}${g.count>1?`<i>${g.count}</i>`:""}</a>`;
}
const out=r=>`<span class="arrow">→</span>${slot({opts:[r.result.id],count:r.result.count},"out")}`;
function recipe(r){
  let body;
  if(r.kind==="grid")body=`<div class="g3">${r.grid.flat().map(g=>slot(g)).join("")}</div>`;
  else if(r.kind==="slots")body=`<div class="line">${r.ings.map(g=>`<span class="lab">${slot(g)}${esc(T(g.label))}</span>`).join("")}</div>`;
  else if(r.kind==="cook")body=`<div class="line">${r.ings.map(g=>slot(g)).join("")}</div><svg class="fire" viewBox="0 0 16 16" width="22" height="22" aria-label="${t("heat")}"><path d="M8 1c1 3 4 4.5 4 8.5A4 4 0 0 1 4 9.5C4 7 5.5 6 6 4c.8 1.2 1 2 1 3 1-1.5 1.3-3.5 1-6z" fill="#e8772e"/></svg>`;
  else body=`<div class="line">${r.ings.map(g=>slot(g)).join("")}</div>`;
  const tm=r.time?fmtT(r.time):"";
  return `<div class="rec"><div class="st"><b>${esc(r.station)}</b><span>${[r.kind==="list"?t("shapeless"):"",tm].filter(Boolean).join(" · ")}</span></div><div class="row">${body}${out(r)}</div></div>`;
}
function noteHtml(s){
  return s.split(/\n\s*\n|\n/).map(p=>"<p>"+esc(p).replace(/\[\[([a-z0-9_:]+)\]\]/g,(m,id)=>{id=id.includes(":")?id:"mechanical:"+id;return `<a href="#${id}">${esc(nm(id))}</a>`}).replace(/\*\*(.+?)\*\*/g,"<b>$1</b>")+"</p>").join("");
}
const fmtT=s=>s>=60?(s/60).toFixed(s%60?1:0)+" min":s+" s";
function finish(h,i){
  stop3d();det.innerHTML=h;det.scrollTop=0;main.classList.add("open");
  document.getElementById("close").onclick=()=>{history.pushState("",document.title,location.pathname+location.search);show(null)};
  if(i.m3d)mount3d(i);
  drawGrid();
}
function show(id){
  sel=id;const i=byId[id];
  if(!i){stop3d();det.innerHTML="";main.classList.remove("open");drawGrid();return}
  const mk=makes[id]||[],us=[...new Set(uses[id]||[])];
  let h=`<div class="dh">${pic(id)}<div><h2>${esc(iname(i))}</h2><div class="id">${esc(id)}</div><div class="tags">${i.cats.map(c=>`<span class="tag">${esc(catName(c))}</span>`).join("")}</div></div><button id="close" aria-label="${t("close")}">×</button></div>`;
  if(i.m3d)h+=`<div class="m3d"><img id="m3dimg" src="${D.images[i.m3d[0].img]}" alt=""><canvas id="m3dc" hidden></canvas></div><p class="hint" id="m3dhint">${t("hint")}</p>`+(i.m3d.length>1?`<div class="vars">${i.m3d.map((v,n)=>`<button class="chip" data-v="${n}" aria-pressed="${n===0}">${esc(v.label)}</button>`).join("")}</div>`:"");
  const note=lang==="en"&&i.note_en||i.note;
  if(note)h+=`<h3>${t("desc")}</h3><div class="note">${noteHtml(note)}</div>`;
  if(i.info)h+=`<h3>${i.kind==="entity"?t("spawn"):i.kind==="multiblock"?t("build"):t("where")}</h3><p class="muted">${esc(T(i.info))}</p>`;
  if(i.kind)return finish(h,i);
  if(i.removedRecipes)h+=`<h3>${t("removed")}</h3><p class="muted">${t("removedTxt")} (${i.removedRecipes.map(esc).join(", ")}).</p>`;
  if(i.fuel)h+=`<h3>${t("fuel")}</h3><p class="muted">${t("burns").replace("{t}",fmtT(i.fuel))} <a href="#mechanical:kiln">Clay Kiln</a>.</p>`;
  if(id==="mechanical:kiln"&&D.fuels.length)h+=`<h3>${t("fuelKiln")}</h3><table>${D.fuels.map(f=>`<tr><td><a href="#${f.ing.opts[0]}">${pic(f.ing.opts[0])}${esc((f.ing.refs||[f.ing.opts[0]]).map(r=>r[0]==="#"?r:nm(r)).join(", "))}</a></td><td>${f.time?fmtT(f.time):""}</td></tr>`).join("")}</table>`;
  h+=`<h3>${t("made")}</h3>`+(mk.length?mk.map(n=>recipe(D.recipes[n])).join(""):`<p class="muted">${t("norec")}</p>`);
  if(us.length){
    const res=[...new Set(us.map(n=>D.recipes[n].result.id))];
    h+=`<h3>${t("used")}</h3><div class="uses">${res.map(r=>`<a class="use" href="#${r}">${pic(r)}${esc(nm(r))}</a>`).join("")}</div>`;
    h+=`<details><summary class="muted" style="cursor:pointer;margin-top:10px">${t("show")} (${us.length})</summary><div style="margin-top:10px">${us.map(n=>recipe(D.recipes[n])).join("")}</div></details>`;
  }
  finish(h,i);
}
// ---- 3D viewer: three.js from cdnjs, loaded on first use (the thumbnails work offline)
const THREE_URL="https://cdnjs.cloudflare.com/ajax/libs/three.js/r128/three.min.js";
let threeP=null,view=null;
let geoP,GEO;
function loadGeo(){return geoP??=new Response(new Blob([Uint8Array.from(atob(D.geo),c=>c.charCodeAt(0))]).stream().pipeThrough(new DecompressionStream("gzip"))).json().then(g=>GEO=g)}
function loadThree(){if(window.THREE)return Promise.resolve(window.THREE);return threeP??=new Promise((ok,no)=>{const s=document.createElement("script");s.src=THREE_URL;s.crossOrigin="anonymous";s.onload=()=>ok(window.THREE);s.onerror=()=>{threeP=null;s.remove();no(new Error("offline"))};document.head.appendChild(s)})}
function stop3d(){if(view){view.dispose();view=null}}
function mount3d(i){
  const img=document.getElementById("m3dimg"),cv=document.getElementById("m3dc"),hint=document.getElementById("m3dhint"),myId=i.id;
  let cur=0;
  document.querySelectorAll(".vars .chip").forEach(b=>b.onclick=()=>{cur=+b.dataset.v;document.querySelectorAll(".vars .chip").forEach(x=>x.setAttribute("aria-pressed",x===b));img.src=D.images[i.m3d[cur].img];if(view)view.set(i.m3d[cur].geo)});
  Promise.all([loadThree(),loadGeo()]).then(([THREE])=>{if(sel!==myId||!document.body.contains(cv)||view)return;cv.hidden=false;img.hidden=true;view=makeView(THREE,cv,i.m3d[cur].geo)}).catch(()=>{hint.textContent=t("offline")});
}
function makeView(THREE,cv,geoKey){
  const r=new THREE.WebGLRenderer({canvas:cv,antialias:true,alpha:true});
  r.setPixelRatio(Math.min(devicePixelRatio||1,2));
  const scene=new THREE.Scene(),cam=new THREE.PerspectiveCamera(30,1,0.01,500),texCache={};
  scene.add(new THREE.AmbientLight(0xffffff,0.62));
  const dl=new THREE.DirectionalLight(0xffffff,0.55);dl.position.set(-0.45,1,-0.7);scene.add(dl);
  let group=null,yaw=Math.atan2(-1,-1),pitch=0.54,dist=3,base=3,drag=null;
  const tex=k=>{if(texCache[k])return texCache[k];const x=new THREE.TextureLoader().load(D.images[k],()=>draw());x.magFilter=x.minFilter=THREE.NearestFilter;x.generateMipmaps=false;x.flipY=false;return texCache[k]=x};
  const clear=()=>{if(group){scene.remove(group);group.traverse(o=>{if(o.geometry)o.geometry.dispose();if(o.material)o.material.dispose()})}};
  function set(gk){
    clear();
    const G=GEO[gk],qd=G.q,per=G.t.map(()=>({p:[],u:[]}));
    group=new THREE.Group();
    for(let n=0;n<qd.length;n+=21){const b=per[qd[n]];for(const k of [0,1,2,0,2,3]){b.p.push(qd[n+1+k*3],qd[n+2+k*3],qd[n+3+k*3]);b.u.push(qd[n+13+k*2],qd[n+14+k*2])}}
    per.forEach((b,ti)=>{if(!b.p.length)return;const g=new THREE.BufferGeometry();g.setAttribute("position",new THREE.Float32BufferAttribute(b.p,3));g.setAttribute("uv",new THREE.Float32BufferAttribute(b.u,2));g.computeVertexNormals();group.add(new THREE.Mesh(g,new THREE.MeshLambertMaterial({map:tex(G.t[ti]),side:THREE.DoubleSide,alphaTest:0.5})))});
    const bb=new THREE.Box3().setFromObject(group),c=bb.getCenter(new THREE.Vector3()),sz=bb.getSize(new THREE.Vector3());
    group.position.sub(c);base=dist=Math.max(sz.x,sz.y,sz.z)*3.2+0.2;scene.add(group);draw();
  }
  function draw(){
    const w=cv.clientWidth,h=cv.clientHeight;if(!w||!h)return;
    r.setSize(w,h,false);cam.aspect=w/h;cam.updateProjectionMatrix();
    cam.position.set(dist*Math.cos(pitch)*Math.cos(yaw),dist*Math.sin(pitch),dist*Math.cos(pitch)*Math.sin(yaw));cam.lookAt(0,0,0);
    r.render(scene,cam);
  }
  cv.onpointerdown=e=>{drag=[e.clientX,e.clientY];cv.setPointerCapture(e.pointerId)};
  cv.onpointermove=e=>{if(!drag)return;yaw+=(e.clientX-drag[0])*0.01;pitch=Math.max(-1.5,Math.min(1.5,pitch+(e.clientY-drag[1])*0.01));drag=[e.clientX,e.clientY];draw()};
  cv.onpointerup=cv.onpointercancel=()=>drag=null;
  cv.onwheel=e=>{e.preventDefault();dist=Math.max(base*0.15,Math.min(base*4,dist*Math.exp(e.deltaY*0.0012)));draw()};
  const ro=new ResizeObserver(draw);ro.observe(cv);
  set(geoKey);
  return {set,dispose(){ro.disconnect();clear();Object.values(texCache).forEach(x=>x.dispose());r.dispose();if(r.forceContextLoss)r.forceContextLoss()}};
}
// ---- guide tab
const G=document.getElementById("guide");
let pathOnly=false,qSel=0,qCh=0,qDone={};
try{qDone=JSON.parse(localStorage.getItem("mreg-quests")||"{}")}catch(e){}
function drawQuests(){
  const chs=(D.guide||[]).map(c=>({c,st:(c.steps||[]).filter(s=>s.path)})).filter(x=>x.st.length);
  const all=chs.flatMap(x=>x.st),key=s=>s.title.en;
  const stat=s=>{const k=all.indexOf(s);return qDone[key(s)]?"done":(k===0||qDone[key(all[k-1])])?"open":"lock"};
  if(qCh>=chs.length)qCh=0;
  const cur=chs[qCh],W=4,GAP=104;
  const pos=k=>{const r=Math.floor(k/W),c=r%2?W-1-k%W:k%W;return [c*GAP+48,r*GAP+48]};
  const rows=Math.ceil(cur.st.length/W),lines=cur.st.slice(1).map((_,k)=>{const a=pos(k),b=pos(k+1);return `<line x1="${a[0]}" y1="${a[1]}" x2="${b[0]}" y2="${b[1]}" class="${qDone[key(cur.st[k])]?"ld":""}"/>`}).join("");
  const nodes=cur.st.map((s,k)=>{const [x,y]=pos(k);return `<button class="qn ${stat(s)}${k===qSel?" on":""}" data-k="${k}" style="left:${x-32}px;top:${y-32}px" title="${esc(T(s.title))}">${s.items[0]?pic(s.items[0]):""}</button>`}).join("");
  const s=cur.st[Math.min(qSel,cur.st.length-1)],d=chs.reduce((n,x)=>n+x.st.filter(z=>qDone[key(z)]).length,0);
  G.querySelector("#qv").innerHTML=`<div class="qtabs">${chs.map((x,i)=>`<button class="chip" data-c="${i}" aria-pressed="${i===qCh}">${esc(T(x.c.title))}<small>${x.st.filter(z=>qDone[key(z)]).length}/${x.st.length}</small></button>`).join("")}</div>
  <p class="intro">${d}/${all.length} ✓</p>
  <div class="qmap" style="height:${rows*GAP}px;width:${W*GAP}px"><svg width="${W*GAP}" height="${rows*GAP}">${lines}</svg>${nodes}</div>
  <div class="step"><h3><span>${all.indexOf(s)+1}</span>${esc(T(s.title))}</h3>${s.items.length?`<div class="uses">${s.items.map(r=>`<a class="use" href="#${r}">${pic(r)}${esc(nm(r))}</a>`).join("")}</div>`:""}<div class="note">${noteHtml(T(s.text))}</div><button class="chip" id="qdone">${qDone[key(s)]?"✓ "+t("undo"):t("complete")}</button></div>`;
  const qv=G.querySelector("#qv");
  qv.querySelector(".qtabs").onclick=e=>{const b=e.target.closest(".chip");if(b){qCh=+b.dataset.c;qSel=0;drawQuests()}};
  qv.querySelector(".qmap").onclick=e=>{const b=e.target.closest(".qn");if(b){qSel=+b.dataset.k;drawQuests()}};
  qv.querySelector("#qdone").onclick=()=>{if(qDone[key(s)])delete qDone[key(s)];else{qDone[key(s)]=1;if(qSel<cur.st.length-1)qSel++}try{localStorage.setItem("mreg-quests",JSON.stringify(qDone))}catch(e){}drawQuests()};
}
function drawGuide(){
  let n=0;
  if(pathOnly){G.innerHTML=`<p class="intro">${t("questIntro")}</p><div id="gmode" style="display:flex;gap:6px;margin:10px 0"><button class="chip" data-p="" aria-pressed="false">${t("allSteps")}</button><button class="chip" data-p="1" aria-pressed="true">${t("steelPath")}</button></div><div id="qv"></div>`;document.getElementById("gmode").onclick=e=>{const b=e.target.closest(".chip");if(b){pathOnly=!!b.dataset.p;drawGuide()}};drawQuests();return}
  G.innerHTML=`<p class="intro">${t("guideIntro")}</p><div id="gmode" style="display:flex;gap:6px;margin:10px 0"><button class="chip" data-p="" aria-pressed="${!pathOnly}">${t("allSteps")}</button><button class="chip" data-p="1" aria-pressed="${pathOnly}">${t("steelPath")}</button></div><nav>${(D.guide||[]).map((c,i)=>`<a class="chip" href="#guide-${i}">${esc(T(c.title))}</a>`).join("")}</nav>`+(D.guide||[]).map((c,i)=>!pathOnly||(c.steps||[]).some(s=>s.path)?`<h2 id="guide-${i}">${esc(T(c.title))}</h2>${c.intro?`<div class="note intro">${noteHtml(T(c.intro))}</div>`:""}`+(c.steps||[]).filter(s=>!pathOnly||s.path).map(s=>`<div class="step"><h3><span>${++n}</span>${esc(T(s.title))}</h3>${(s.items||[]).length?`<div class="uses">${s.items.map(r=>`<a class="use" href="#${r}">${pic(r)}${esc(nm(r))}</a>`).join("")}</div>`:""}<div class="note">${noteHtml(T(s.text))}</div></div>`).join(""):"").join("");
  document.getElementById("gmode").onclick=e=>{const b=e.target.closest(".chip");if(b){pathOnly=!!b.dataset.p;drawGuide()}};
}
function setTab(g){
  document.body.classList.toggle("g",g);
  document.querySelectorAll("#tabs button").forEach(b=>b.setAttribute("aria-selected",(b.dataset.t==="guide")===g));
}
document.getElementById("tabs").onclick=e=>{const b=e.target.closest("button");if(!b)return;const g=b.dataset.t==="guide";if(g)location.hash="guide";else if(document.body.classList.contains("g"))history.pushState("",document.title,location.pathname+location.search),route()};
// ---- language
function applyLang(){
  document.documentElement.lang=lang;document.getElementById("h1s").textContent=t("reg");q.placeholder=t("search");q.setAttribute("aria-label",t("search"));
  document.querySelectorAll(".lang button").forEach(b=>b.setAttribute("aria-pressed",b.dataset.l===lang));
  document.querySelectorAll("#tabs button").forEach(b=>b.textContent=t(b.dataset.t==="guide"?"tabGuide":"tabReg"));drawGuide();
  const items=D.items.filter(i=>!i.kind&&inAll(i)).length,cre=D.items.filter(i=>i.kind==="entity").length,mods=D.items.filter(i=>i.m3d).length;
  document.getElementById("sum").textContent=t("summary").replace("{i}",items).replace("{r}",D.recipes.length).replace("{c}",cre).replace("{m}",mods);
  drawChips();drawSubs();if(sel)show(sel);else drawGrid();
}
document.querySelector(".lang").onclick=e=>{const b=e.target.closest("button");if(!b||b.dataset.l===lang)return;lang=b.dataset.l;try{localStorage.setItem("mreg-lang",lang)}catch(err){}applyLang()};
function route(){
  const h=decodeURIComponent(location.hash.slice(1));
  if(h==="guide"||h.startsWith("guide-")){setTab(true);const el=document.getElementById(h);if(el&&h!=="guide")el.scrollIntoView();else scrollTo(0,0);return}
  const was=document.body.classList.contains("g");setTab(false);show(h||null);if(was)scrollTo(0,0);
}
addEventListener("hashchange",route);
addEventListener("keydown",e=>{if(e.key==="Escape"&&sel)document.getElementById("close").click();if(e.key==="/"&&document.activeElement!==q){e.preventDefault();q.focus()}});
applyLang();route();
</script>
</body>
</html>
"""

if __name__ == "__main__":
    try:
        main()
    except Exception as e:  # last resort: never leave the user with a traceback and no output
        import traceback
        traceback.print_exc()
        print(f"FEL: {e}")
        sys.exit(1)
