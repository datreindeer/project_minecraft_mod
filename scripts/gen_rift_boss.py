"""The Sunless One (rift/RiftBoss): its model and skin (client/people/SunlessGeometry.java), lang and loot.
Run after gen_rift_monsters.py. Run: python scripts/gen_rift_boss.py
"""
import math

from box_paint import Model, h, java_method, lit, pack, paint, write_java
from gen_rift_monsters import A, D, ROOT, S, cracks, entry, grain, material, mirrored, write

SIZE = (256, 256)


def own(m, q):
    """(rgb or None, shines) for what only the Sunless One is made of; everything else is the creatures'."""
    g = h(q.tx, q.ty, 61)
    if m == "void":  # robes of the dark between: near black, with a slow red grain
        if m == "void" and (q.i * 7 + q.j * 3) % 23 == 0 and g > 0.55:
            return (112, 14, 10), True
        return grain(q, (16, 8, 14), 0.5), False
    if m == "sunflesh":
        return cracks(q, (28, 14, 16), 0.5, (240, 84, 12), 67)
    if m == "rib":
        return grain(q, (150, 128, 108), 0.3), False
    if m == "eye":  # the whole front of the head: one eye like a sun, slit down the middle
        if q.face != "front":
            return cracks(q, (60, 16, 8), 0.7, (255, 120, 20), 71)
        dx, dy = (q.i - (q.fw - 1) / 2) / (q.fw / 2), (q.j - (q.fh - 1) / 2) / (q.fh / 2)
        r = math.hypot(dx, dy)
        if r > 1.02:
            return grain(q, (40, 12, 8), 0.3), False
        if abs(dx) < 0.16 * max(0.0, 1 - (dy / 0.82) ** 2) + 0.02 and abs(dy) < 0.82:
            return (12, 0, 0), False
        ray = 0.5 + 0.5 * math.sin(math.atan2(dy, dx) * 23 + g)
        heat = max(0.0, 1.15 - r * 1.15) + ray * 0.18
        colour = ((255, 246, 200) if heat > 0.85 else (255, 190, 60) if heat > 0.55 else (240, 100, 14) if heat > 0.3
                  else (156, 26, 6))
        return colour, True
    if m == "corona":  # the flames standing out round it, white at the root
        t = q.j / max(1, q.fh - 1)
        return ((255, 220, 120) if t > 0.75 else (255, 130, 24) if t > 0.4 else (190, 44, 8)), True
    return material(m, q)


def sunless(m):
    """Some seven blocks of him: a gaunt giant in black plate and trailing dark, ribs open over a furnace, arms to its
    knees, and for a head one burning eye in a crown of flame."""
    m.part("body", None, (0, -4, 0))
    m.box("body", "sunflesh", -7, -16, -3, 14, 12, 7)
    m.box("body", "void", -5, -4, -2.5, 10, 8, 6)
    for k in range(4):  # ribs standing open
        for sx in (-1, 1):
            m.box("body", "rib", mirrored(sx, 1.5, 6), -14 + k * 2.6, -4.6, 6, 1, 2)
    m.box("body", "rib", -1, -15, -4.4, 2, 11, 1)
    m.box("body", "plate", -10, -19, -4, 20, 4, 9)
    m.part("skirt", "body", (0, 4, 0.5))
    m.box("skirt", "void", -6, 0, -3, 12, 10, 7)
    m.part("tatter", "skirt", (0, 10, 0))
    m.box("tatter", "shroud_end", -7.5, 0, -3.5, 15, 14, 8)
    m.part("cape", "body", (0, -17, 5), (0.14, 0, 0))
    m.box("cape", "void", -10, 0, 0, 20, 16, 1)
    m.part("cape_end", "cape", (0, 16, 0), (0.1, 0, 0))
    m.box("cape_end", "shroud_end", -12, 0, 0, 24, 18, 1)
    for side, sx in (("right", -1), ("left", 1)):
        m.box("body", "plate", mirrored(sx, 8, 8), -22, -4, 8, 6, 9)
        for x, tall in ((9, 7), (12, 11), (15, 6)):
            m.box("body", "horn", mirrored(sx, x, 2), -22 - tall, -1, 2, tall, 2)
        m.part(f"{side}_arm", "body", (13 * sx, -17, 0.5), (0, 0, -0.14 * sx))
        m.box(f"{side}_arm", "void", -2.5, 0, -2.5, 5, 13, 5)
        m.box(f"{side}_arm", "plate", -3, 8, -3, 6, 6, 6)
        m.part(f"{side}_fore", f"{side}_arm", (0, 13, 0), (-0.25, 0, 0))
        m.box(f"{side}_fore", "sunflesh", -2, 0, -2, 4, 13, 4)
        m.box(f"{side}_fore", "plate", -3, 8, -3, 6, 4, 6)
        for fx, fz, long in ((-3, -2, 7), (-1, -3, 9), (1, -2, 7), (2, 1, 5)):
            m.box(f"{side}_fore", "rib", fx, 13, fz, 1, long, 1)
    m.part("neck", "body", (0, -19, 0))
    m.box("neck", "sunflesh", -2, -4, -2, 4, 4, 4)
    m.part("head", "neck", (0, -13, 0))
    m.box("head", "eye", -9, -9, -3, 18, 18, 4)
    # the eye is a ball: rings of burning flesh stepping in behind its face
    m.box("head", "sunflesh", -8, -8, 1, 16, 16, 3)
    m.box("head", "sunflesh", -6, -6, 4, 12, 12, 3)
    m.box("head", "sunflesh", -3, -3, 7, 6, 6, 2)
    for x, y, w, hh in ((-10, -6, 1, 12), (9, -6, 1, 12), (-6, -10, 12, 1), (-6, 9, 12, 1)):
        m.box("head", "sunflesh", x, y, -2, w, hh, 4)
    m.part("corona", "head", (0, 0, 3))
    for k in range(16):
        m.part(f"ray{k}", "corona", (0, 0, 0), (0, 0, k / 16 * math.tau))
        long = (13, 7, 10, 7)[k % 4]
        m.box(f"ray{k}", "corona", -1.5, -10 - long // 2, 0, 3, long // 2, 1)
        m.box(f"ray{k}", "corona", -0.5, -10 - long, 0, 1, long - long // 2, 1)


def build():
    tex = A / "textures/entity/rift"
    tex.mkdir(parents=True, exist_ok=True)
    uv = None
    for suffix in ("", "_glow"):
        def colour(m, q, glow=suffix):
            c, shines = own(m, q)
            if c is None:
                return None
            if glow:
                return tuple(c) if shines else None
            return tuple(c) if shines else lit(tuple(c), q, -45.0, 24.0)

        model = Model("sunless", SIZE, 1, colour)
        sunless(model)
        if uv is None:
            uv = pack(model.parts, *SIZE)
            write_java(ROOT / "src/main/java/com/mechanical/client/people/SunlessGeometry.java", "com.mechanical.client.people",
                       "SunlessGeometry", "scripts/gen_rift_boss.py", [java_method("sunless", model.parts, uv, SIZE)])
        paint(model.parts, uv, SIZE).save(tex / f"sunless_one{suffix}.png")
    write(D / "loot_table/entities/sunless_one.json", {"type": "minecraft:entity", "pools": [
        entry(S + "umbrite_ingot", None, 3, 5), entry(S + "runed_shard", None, 6, 10), entry(S + "rough_eyestone", None, 2, 3),
        entry(S + "sunless_coin", None, 4, 8)], "random_sequence": S + "entities/sunless_one"})


LANG = {
    "entity.mechanical.sunless_one": "The Sunless One",
    "message.mechanical.rift.boss_wakes": "The Eye turns its whole regard on you. The Sunless One rises",
    "message.mechanical.rift.boss_pillars": "The pillars groan. There will be less to hide behind",
    "message.mechanical.rift.boss_open": "The Eye closes against you. Strike it while it gathers its light",
}


def add_lang():
    import json
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    build()
    add_lang()
    print("rift boss ok")
