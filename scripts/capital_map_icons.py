"""The Capital's place icons for the map: one data set, pasted into MapArt.java and dashboard/app.js, and a preview sheet."""
import re, sys
from PIL import Image, ImageDraw


def oval(cx, cy, rx, ry):
    kx, ky = rx * 0.5523, ry * 0.5523
    f = lambda v: ("%.2f" % v).rstrip("0").rstrip(".")
    return (f"M{f(cx - rx)} {f(cy)} C{f(cx - rx)} {f(cy - ky)} {f(cx - kx)} {f(cy - ry)} {f(cx)} {f(cy - ry)} "
            f"C{f(cx + kx)} {f(cy - ry)} {f(cx + rx)} {f(cy - ky)} {f(cx + rx)} {f(cy)} "
            f"C{f(cx + rx)} {f(cy + ky)} {f(cx + kx)} {f(cy + ry)} {f(cx)} {f(cy + ry)} "
            f"C{f(cx - kx)} {f(cy + ry)} {f(cx - rx)} {f(cy + ky)} {f(cx - rx)} {f(cy)} Z")


def mirror(d):
    """The path flipped left to right."""
    out, k = [], 0
    for w in re.sub(r"([MLCZ])", r" \1 ", d).split():
        if w in "MLCZ":
            out.append(w)
            k = 0
        else:
            v = float(w)
            out.append(("%g" % (-v if k % 2 == 0 else v)))
            k += 1
    return re.sub(r"([MLC]) ", r"\1", " ".join(out))


GOLD, BLUE, CREAM, PALE, LIGHT, DARK, BROWN, RED, INK = "e8be4a", "2e4494", "f6ecd0", "d6cfbf", "fae080", "c4922c", "8a6238", "d8563c", "0e0c16"
DISC = [(oval(0, 0, 11.6, 11.6), GOLD), (oval(0, 0, 9.9, 9.9), BLUE)]
blade = "M5 -7.4 L7.4 -7.4 L7.4 -5 L-2 4.4 L-4.4 2"
guard = "M-5.8 1.6 L-1.6 5.8 L-2.8 7 L-7 2.8 Z"
grip = "M-5 4 L-4 5 L-6.6 7.6 L-7.6 6.6 Z"
ICONS = {
    # (n in the plan, English name): a gold-rimmed blue roundel, the place's sign on it
    "castle": (1, "Royal Castle", [
        ("M-7 7 L-7 -2.6 L-5.6 -2.6 L-5.6 -1.2 L-4.2 -1.2 L-4.2 -2.6 L-2.8 -2.6 L-2.8 0.4 L-2.2 0.4 L-2.2 -5.6 L-0.9 -5.6 L-0.9 -4.4 L0.9 -4.4 L0.9 -5.6 L2.2 -5.6 L2.2 0.4 L2.8 0.4 L2.8 -2.6 L4.2 -2.6 L4.2 -1.2 L5.6 -1.2 L5.6 -2.6 L7 -2.6 L7 7 Z", CREAM),
        ("M-0.35 -4.4 L-0.35 -9.2 L3.4 -8 L0.35 -6.9 L0.35 -4.4 Z", LIGHT),
        ("M-1.6 7 L-1.6 4 C-1.6 2.2 1.6 2.2 1.6 4 L1.6 7 Z", INK),
        ("M-5.4 2 L-4.4 2 L-4.4 4 L-5.4 4 Z M4.4 2 L5.4 2 L5.4 4 L4.4 4 Z M-0.5 -2.4 L0.5 -2.4 L0.5 -0.4 L-0.5 -0.4 Z", BLUE)]),
    "market": (5, "Great Market", [
        ("M-6.6 -1.2 L-5.6 -1.2 L-5.6 7 L-6.6 7 Z M5.6 -1.2 L6.6 -1.2 L6.6 7 L5.6 7 Z", PALE),
        ("M-5.6 2.6 L5.6 2.6 L5.6 7 L-5.6 7 Z", DARK),
        ("M-4 2.6 C-4 0.4 -1.2 0.4 -1.2 2.6 Z M-0.6 2.6 C-0.6 0.8 1.8 0.8 1.8 2.6 Z M2.2 2.6 C2.2 1 4.4 1 4.4 2.6 Z", LIGHT),
        ("M-8 -1 L-6.2 -6.4 L6.2 -6.4 L8 -1 Z", CREAM),
        ("M-3.72 -6.4 L-1.24 -6.4 L-1.6 -1 L-4.8 -1 Z M1.24 -6.4 L3.72 -6.4 L4.8 -1 L1.6 -1 Z M-6.2 -6.4 L-8 -1 L-8 -1 Z", RED),
        ("M-8 -1 C-8 1 -4.8 1 -4.8 -1 Z M-1.6 -1 C-1.6 1 1.6 1 1.6 -1 Z M4.8 -1 C4.8 1 8 1 8 -1 Z", CREAM),
        ("M-4.8 -1 C-4.8 1 -1.6 1 -1.6 -1 Z M1.6 -1 C1.6 1 4.8 1 4.8 -1 Z", RED)]),
    "melee_guild": (12, "Melee Guild", [
        (blade + " Z", CREAM), (mirror(blade) + " Z", PALE),
        (guard + " " + mirror(guard), LIGHT), (grip + " " + mirror(grip), DARK)]),
    "archery_guild": (13, "Archery Guild", [
        ("M-3.2 -8 C5.6 -4.8 5.6 4.8 -3.2 8 L-3.9 6.7 C2.9 4 2.9 -4 -3.9 -6.7 Z", DARK),
        ("M-3.75 -7.2 L-3.15 -7.2 L-3.15 7.2 L-3.75 7.2 Z", CREAM),
        ("M-6.6 -0.45 L5 -0.45 L5 0.45 L-6.6 0.45 Z", LIGHT),
        ("M4.4 -2 L8.4 0 L4.4 2 Z M-8 -1.7 L-5.8 -1.7 L-4.8 0 L-5.8 1.7 L-8 1.7 L-7 0 Z", CREAM)]),
    "magic_guild": (14, "Magic Guild", [
        ("M0 -8.2 L1.7 -1.7 L8.2 0 L1.7 1.7 L0 8.2 L-1.7 1.7 L-8.2 0 L-1.7 -1.7 Z", "d9c2ff"),
        ("M0 -4.4 L0.9 -0.9 L4.4 0 L0.9 0.9 L0 4.4 L-0.9 0.9 L-4.4 0 L-0.9 -0.9 Z", "ffffff"),
        ("M5 -6.6 L5.6 -5.1 L7.1 -4.5 L5.6 -3.9 L5 -2.4 L4.4 -3.9 L2.9 -4.5 L4.4 -5.1 Z M-5 2.8 L-4.5 4.1 L-3.2 4.6 L-4.5 5.1 L-5 6.4 L-5.5 5.1 L-6.8 4.6 L-5.5 4.1 Z", LIGHT)]),
    "harbour": (10, "Harbour", [
        ("M-7.2 1.4 L-5.3 0.9 C-4.7 4 -2 5.6 0 5.8 C2 5.6 4.7 4 5.3 0.9 L7.2 1.4 C6.5 5.5 3 8.2 0 8.4 C-3 8.2 -6.5 5.5 -7.2 1.4 Z", CREAM),
        ("M-8.4 3 L-6.7 -0.8 L-4.2 2.2 Z M8.4 3 L6.7 -0.8 L4.2 2.2 Z", CREAM),
        ("M-0.85 -5 L0.85 -5 L0.85 7 L-0.85 7 Z M-4.2 -3.6 L4.2 -3.6 L4.2 -2.1 L-4.2 -2.1 Z", CREAM),
        (oval(0, -6.6, 2.1, 2.1), LIGHT), (oval(0, -6.6, 0.9, 0.9), BLUE)]),
    "cathedral": (15, "Cathedral", [
        ("M-7.2 7 L-7.2 2.2 L-2.3 -0.6 L-2.3 7 Z M2.3 7 L2.3 -0.6 L7.2 2.2 L7.2 7 Z", PALE),
        ("M-2.3 7 L-2.3 -2.2 L0 -6.2 L2.3 -2.2 L2.3 7 Z", CREAM),
        ("M-0.45 -9.4 L0.45 -9.4 L0.45 -8.4 L1.5 -8.4 L1.5 -7.5 L0.45 -7.5 L0.45 -6 L-0.45 -6 L-0.45 -7.5 L-1.5 -7.5 L-1.5 -8.4 L-0.45 -8.4 Z", LIGHT),
        (oval(0, 0, 1.1, 1.1), LIGHT),
        ("M-1.1 7 L-1.1 4.4 C-1.1 3 1.1 3 1.1 4.4 L1.1 7 Z", INK),
        ("M-5.6 3.6 L-4.4 3.6 L-4.4 5.6 L-5.6 5.6 Z M4.4 3.6 L5.6 3.6 L5.6 5.6 L4.4 5.6 Z", BLUE)]),
    "library": (17, "Library", [
        ("M-8 -3.4 L8 -3.4 L8 6.6 L0 7.6 L-8 6.6 Z", BROWN),
        ("M-7.4 -4.2 C-5 -5.6 -2 -5.2 0 -3.8 L0 6 C-2 4.6 -5 4.2 -7.4 5.6 Z", CREAM),
        ("M7.4 -4.2 C5 -5.6 2 -5.2 0 -3.8 L0 6 C2 4.6 5 4.2 7.4 5.6 Z", "e4d8b8"),
        ("M-6 -2.2 L-1.5 -1.6 L-1.5 -0.9 L-6 -1.5 Z M-6 0.4 L-1.5 1 L-1.5 1.7 L-6 1.1 Z M-6 3 L-1.5 3.6 L-1.5 4.3 L-6 3.7 Z "
         "M6 -2.2 L1.5 -1.6 L1.5 -0.9 L6 -1.5 Z M6 0.4 L1.5 1 L1.5 1.7 L6 1.1 Z", BROWN),
        ("M2.6 2.2 L4 2.4 L4 8.2 L3.3 7.4 L2.6 8 Z", RED)]),
    "arena": (18, "Arena", [
        (oval(0, 1.6, 8.4, 5.6), PALE), (oval(0, 0.6, 8.4, 5.2), CREAM), (oval(0, 0.8, 5.6, 3), DARK), (oval(0, 1.2, 4.4, 2.1), LIGHT),
        ("M-6.6 3.6 L-5.6 4.4 L-5.6 6 L-6.6 5.2 Z M-3.6 5.3 L-2.5 5.6 L-2.5 7 L-3.6 6.7 Z M-0.55 5.8 L0.55 5.8 L0.55 7.2 L-0.55 7.2 Z M3.6 5.3 L2.5 5.6 L2.5 7 L3.6 6.7 Z M6.6 3.6 L5.6 4.4 L5.6 6 L6.6 5.2 Z", BLUE),
        ("M-4.4 -3.6 L-4.4 -8.6 L-1.2 -7.5 L-3.8 -6.5 L-3.8 -3.9 Z M3.8 -3.9 L3.8 -8.6 L7 -7.5 L4.4 -6.5 L4.4 -3.6 Z", LIGHT)]),
    "bank": (8, "Bank", [
        ("M-7 4.6 L1 4.6 L1 6 C1 8.4 -7 8.4 -7 6 Z", DARK), (oval(-3, 4.6, 4, 1.9), LIGHT),
        ("M-6.4 1.2 L1.6 1.2 L1.6 2.6 C1.6 5 -6.4 5 -6.4 2.6 Z", DARK), (oval(-2.4, 1.2, 4, 1.9), LIGHT),
        ("M-7 -2.2 L1 -2.2 L1 -0.8 C1 1.6 -7 1.6 -7 -0.8 Z", DARK), (oval(-3, -2.2, 4, 1.9), LIGHT), (oval(-3, -2.2, 2.2, 0.9), DARK),
        (oval(4.4, -3.6, 3.6, 3.6), DARK), (oval(4.4, -3.6, 2.9, 2.9), LIGHT),
        ("M3.3 -4.4 L3.9 -5.6 L4.4 -4.6 L4.9 -5.6 L5.5 -4.4 L5.5 -2.2 L3.3 -2.2 Z", DARK)]),
    "craft": (7, "Crafters' Streets", [
        ("M-7.4 0.4 L4.6 0.4 L4.6 -0.6 L8.2 -0.6 L8.2 1.4 L5.4 3 L3 3 L2 5.2 L4.2 6.2 L4.2 7.8 L-5.2 7.8 L-5.2 6.2 L-3 5.2 L-4 3 L-7.4 3 Z", CREAM),
        ("M-2.9 -6.6 L-2.1 -7.6 L5.6 -2 L4.8 -1 Z", DARK),
        ("M-6.4 -6.4 L-2.8 -9.2 L-0.4 -6 L-4 -3.2 Z", PALE)]),
    "inn": (20, "Inn", [
        ("M3 -1 L5.2 -1 C8 -1 8 5.2 5.2 5.2 L3 5.2 L3 3.7 L4.8 3.7 C6.1 3.7 6.1 0.5 4.8 0.5 L3 0.5 Z", CREAM),
        ("M-5.2 -3 L3.2 -3 L3.2 7.4 L-5.2 7.4 Z", DARK),
        ("M-5.2 0 L3.2 0 L3.2 1 L-5.2 1 Z M-5.2 4.6 L3.2 4.6 L3.2 5.6 L-5.2 5.6 Z", BROWN),
        ("M-6.2 -2.4 C-7 -5.6 -3.6 -6.8 -2.8 -5 C-2 -7.8 2 -7.4 1.8 -5 C4 -6.2 5.2 -3.4 3.9 -2.4 L3.2 -2.4 L3.2 -1.2 L-3 -1.2 C-3 0.6 -5.2 0.6 -5.2 -1.2 L-5.2 -2.4 Z", CREAM)]),
}


def points(d, k, o):
    """Each closed sub-path as a list of pixel points."""
    subs, cur, at = [], [], (0, 0)
    words = re.sub(r"([MLCZ])", r" \1 ", d).split()
    i, cmd = 0, ""
    while i < len(words):
        if words[i] in "MLCZ":
            cmd = words[i]
            i += 1
            if cmd == "Z":
                subs.append(cur)
                cur = []
            continue
        if cmd == "C":
            p = [float(v) for v in words[i:i + 6]]
            i += 6
            for s in range(1, 13):
                t = s / 12
                x = (1 - t) ** 3 * at[0] + 3 * (1 - t) ** 2 * t * p[0] + 3 * (1 - t) * t * t * p[2] + t ** 3 * p[4]
                y = (1 - t) ** 3 * at[1] + 3 * (1 - t) ** 2 * t * p[1] + 3 * (1 - t) * t * t * p[3] + t ** 3 * p[5]
                cur.append((x, y))
            at = (p[4], p[5])
        else:
            at = (float(words[i]), float(words[i + 1]))
            i += 2
            cur.append(at)
    return [[(o + x * k, o + y * k) for x, y in s] for s in subs if len(s) > 2]


def preview(path):
    k, cell = 12, 28 * 12
    sheet = Image.new("RGB", (cell * 6, cell * 2), (214, 196, 158))
    g = ImageDraw.Draw(sheet)
    for n, (kind, (_, _, parts)) in enumerate(ICONS.items()):
        tile = Image.new("RGBA", (cell, cell), (0, 0, 0, 0))
        t = ImageDraw.Draw(tile)
        t.ellipse([cell / 2 - 12.6 * k, cell / 2 - 12.6 * k, cell / 2 + 12.6 * k, cell / 2 + 12.6 * k], fill=(18, 13, 9, 235))
        for d, fill in DISC + parts:
            for poly in points(d, k, cell / 2):
                t.polygon(poly, fill="#" + fill)
        sheet.paste(tile, (n % 6 * cell, n // 6 * cell), tile)
    big = sheet.resize((cell * 6 // 3, cell * 2 // 3), Image.LANCZOS)
    small = sheet.resize((cell * 6 // 16, cell * 2 // 16), Image.LANCZOS)  # as on the map, 21 px
    out = Image.new("RGB", (big.width, big.height + small.height * 3 + 20), (214, 196, 158))
    out.paste(big, (0, 0))
    out.paste(small.resize((small.width * 3, small.height * 3), Image.NEAREST), (0, big.height + 10))
    out.save(path)


def patch(root):
    java = "        // the Capital's places: a gold-rimmed blue roundel with the place's sign (scripts/capital_map_icons.py)\n"
    js = ""
    for kind, (_, name, parts) in ICONS.items():
        java += f'        shapes("capital_{kind}", new String[][] {{\n' + ",\n".join(f'                {{"{d}", "{c}"}}' for d, c in DISC + parts) + "});\n"
        js += f'    capital_{kind}: {{ name: "{name}", plural: "{name}", parts: [\n' + ",\n".join(f'      ["{d}", "#{c}"]' for d, c in DISC + parts) + "] },\n"
    p = root + "/src/main/java/com/mechanical/client/map/MapArt.java"
    s = open(p, encoding="utf-8").read()
    a = '        shapes("tribe_village", new String[][] {'
    assert s.count(a) == 1 and "capital_castle" not in s
    open(p, "w", encoding="utf-8").write(s.replace(a, java + a))
    p = root + "/src/main/resources/assets/mechanical/dashboard/app.js"
    s = open(p, encoding="utf-8").read()
    a = '    capital: { name: "The Capital", plural: "The Capital", parts: ['
    b = '!k.endsWith("_gate")'
    assert s.count(a) == 1 and s.count(b) == 1 and "capital_castle" not in s
    open(p, "w", encoding="utf-8").write(s.replace(a, js + a).replace(b, '!k.startsWith("capital_")'))
    import json
    p = root + "/src/main/resources/assets/mechanical/lang/en_us.json"
    d = json.load(open(p, encoding="utf-8"))
    for kind, (_, name, _) in ICONS.items():
        d[f"gui.mechanical.map.place.capital_{kind}"] = name
    open(p, "w", encoding="utf-8").write(json.dumps(d, indent=2, ensure_ascii=False) + "\n")
    print("        " + ", ".join(f'{n}, "{kind}"' for kind, (n, _, _) in ICONS.items()))


if __name__ == "__main__":
    preview(sys.argv[1])
    if len(sys.argv) > 2:
        patch(sys.argv[2])
