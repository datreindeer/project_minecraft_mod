"""The ending of the Rift (rift/RiftVictory, rift/RiftStones): the way home on the throne floor, the Stable Waystone,
the stone made stable (the Corrupt Waystone's cells recoloured in the Watch's pale light), the rotted ground, lang, tags.
Run after gen_corrupt_waystone.py (its cell models and textures are read) and gen_rift_boss.py.
Run: python scripts/gen_rift_end.py
"""
import json
import math
import random
from pathlib import Path

import numpy as np
from PIL import Image
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
BLOCK = A / "textures/block"
S = "mechanical:"


def write(path, obj):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def ramp(values, stops):
    xs = [s[0] for s in stops]
    return np.stack([np.interp(values, xs, [s[1][i] for s in stops]) for i in range(3)], -1)


def recolour(source, name, stops):
    """A texture (and its animation) in new colours, keeping what is light and what is dark."""
    img = np.array(Image.open(BLOCK / f"{source}.png").convert("RGBA")).astype(float)
    level = img[..., :3].max(-1)
    out = np.dstack([ramp(level, stops), img[..., 3]])
    Image.fromarray(out.clip(0, 255).astype(np.uint8), "RGBA").save(BLOCK / f"{name}.png")
    meta = BLOCK / f"{source}.png.mcmeta"
    if meta.exists():
        (BLOCK / f"{name}.png.mcmeta").write_text(meta.read_text(encoding="utf-8"), encoding="utf-8")


STONE = [(0, (44, 54, 52)), (20, (86, 104, 100)), (40, (132, 154, 146)), (70, (186, 206, 196)), (255, (238, 250, 244))]
LIGHT = [(0, (14, 62, 40)), (60, (40, 150, 92)), (130, (104, 226, 150)), (200, (194, 255, 214)), (255, (250, 255, 252))]


def stable_stone():
    for name in ("corrupt_waystone_stone", "corrupt_waystone_stone2"):
        recolour(name, name.replace("corrupt", "stable"), STONE)
    for name in ["corrupt_waystone_core"] + [f"corrupt_waystone_cracks_{i}" for i in range(3)]:
        recolour(name, name.replace("corrupt", "stable"), LIGHT)
    state = json.loads((A / "blockstates/corrupt_waystone.json").read_text(encoding="utf-8"))
    variants = {}
    for key, value in state["variants"].items():
        cell = ",".join(p for p in key.split(",") if not p.startswith("stable="))
        if cell + ",stable=false" in variants:
            continue
        cx, cy, cz = (int(p.split("=")[1]) for p in cell.split(","))
        plain = f"corrupt_waystone_{cx}_{cy}_{cz}"
        textures = json.loads((A / f"models/block/{plain}.json").read_text(encoding="utf-8"))["textures"]
        write(A / f"models/block/stable_stone_{cx}_{cy}_{cz}.json", {"parent": S + "block/" + plain, "textures": {
            k: v.replace("corrupt_waystone", "stable_waystone") for k, v in textures.items()}})
        variants[cell + ",stable=false"] = {"model": S + "block/" + plain}
        variants[cell + ",stable=true"] = {"model": S + f"block/stable_stone_{cx}_{cy}_{cz}"}
    write(A / "blockstates/corrupt_waystone.json", {"variants": variants})


def box(frm, to, tex, glow=False):
    faces = {}
    for face in ("north", "south", "east", "west", "up", "down"):
        (x0, y0, z0), (x1, y1, z1) = frm, to
        u = (x0, x1) if face in ("north", "south", "up", "down") else (z0, z1)
        v = (z0, z1) if face in ("up", "down") else (16 - min(16, y1 - y0), 16)
        faces[face] = {"texture": tex, "uv": [max(0, u[0]) % 16, v[0], min(16, max(0, u[0]) % 16 + (u[1] - u[0])), min(16, v[1])]}
    out = {"from": frm, "to": to, "faces": faces}
    if glow:
        out["light_emission"] = 15
        out["shade"] = False
    return out


def way_stones():
    rng = random.Random(5)
    # a rune face for the small stone: pale stone with a green ring and an open eye that no longer burns
    rune = np.array(Image.open(BLOCK / "stable_waystone_stone.png").convert("RGBA").crop((0, 0, 16, 16)))
    for y in range(16):
        for x in range(16):
            r = math.hypot((x - 7.5) / 1.0, (y - 7.5) / 1.3)
            if 3.6 < r < 4.6 or (abs(x - 7.5) < 1 and 5 <= y <= 10) or (y in (1, 14) and 4 <= x <= 11):
                rune[y, x] = (150 + rng.randrange(40), 255, 190 + rng.randrange(40), 255)
    Image.fromarray(rune, "RGBA").save(BLOCK / "stable_rune.png")
    stone, light, mark = S + "block/stable_waystone_stone", S + "block/stable_waystone_core", S + "block/stable_rune"
    write(A / "models/block/stable_waystone.json", {"parent": "minecraft:block/block", "textures": {
        "particle": stone, "stone": stone, "light": light, "mark": mark}, "elements": [
        box([3, 0, 3], [13, 2, 13], "#stone"), box([4, 2, 4], [12, 3, 12], "#stone"),
        box([5, 3, 5], [11, 13, 11], "#mark", True), box([6, 13, 6], [10, 15, 10], "#stone"),
        box([7, 15, 7], [9, 16, 9], "#light", True)]})
    write(A / "blockstates/stable_waystone.json", {"variants": {"": {"model": S + "block/stable_waystone"}}})
    write(A / "items/stable_waystone.json", {"model": {"type": "minecraft:model", "model": S + "block/stable_waystone"}})
    shards = [box([2, 0, 2], [14, 3, 14], "#stone"), box([5, 3, 5], [11, 29, 11], "#light", True),
              box([6, 29, 6], [10, 32, 10], "#mark", True)]
    for x, z, tall in ((2, 6, 17), (11, 9, 21), (7, 1, 13), (6, 12, 15)):
        shards.append(box([x, 3, z], [x + 3, tall, z + 3], "#mark", True))
    write(A / "models/block/rift_way_home.json", {"parent": "minecraft:block/block", "textures": {
        "particle": stone, "stone": stone, "light": light, "mark": mark}, "elements": shards})
    write(A / "blockstates/rift_way_home.json", {"variants": {"": {"model": S + "block/rift_way_home"}}})
    write(A / "items/rift_way_home.json", {"model": {"type": "minecraft:model", "model": S + "block/rift_way_home"}})


def earth_look(rng):
    """Scorched clods split by cracks; some cracks glow red-hot, the rest are black crevices. Tiles on all sides."""
    pts = [(rng.uniform(0, 16), rng.uniform(0, 16)) for _ in range(8)]
    tone = [rng.uniform(0.7, 1.25) for _ in pts]
    glowing = {}
    out = np.zeros((16, 16, 4), np.uint8)
    for y in range(16):
        for x in range(16):
            d = sorted((min(abs(px - x - .5 + dx) ** 2 + abs(py - y - .5 + dy) ** 2 for dx in (-16, 0, 16) for dy in (-16, 0, 16)) ** .5, i)
                       for i, (px, py) in enumerate(pts))
            (d1, a), (d2, b) = d[0], d[1]
            edge = d2 - d1
            speck = rng.uniform(-1, 1)
            base = np.array((46, 29, 25)) * tone[a] * (1 + 0.16 * speck)
            base[2] *= 0.9
            if edge < 2.6:  # clod rim falls away into the crack
                base *= 0.45 + 0.2 * edge
            elif edge < 3.6 and (x + y) % 2 == 0:  # lit rim on the upper-left of a clod
                base *= 1.25
            glow = glowing.setdefault((min(a, b), max(a, b)), rng.random() < 0.25)
            if edge < 0.95:
                if glow:
                    t = 1 - edge / 0.95
                    base = np.array((95 + 110 * t, 8 + 30 * t * t, 6 + 6 * t)) * (0.85 + 0.15 * rng.random())
                else:
                    base = np.array((9, 6, 7))
            elif glow and edge < 1.5:
                base = base * 0.7 + np.array((45, 5, 4))  # the heat bleeds into the crumbs beside the crack
            out[y, x] = (*base.clip(0, 255), 255)
    for _ in range(2):  # loose embers
        out[rng.randrange(16), rng.randrange(16)] = (230, 90 + rng.randrange(60), 20, 255)
    return out


def rot():
    """Ground the corrupt stone has spoiled: earth gone black and cracked, and rock the same."""
    for name, base, seed in (("corrupted_earth", [(0, (14, 9, 9)), (30, (30, 18, 17)), (70, (46, 28, 25)), (255, (80, 50, 42))], 31),
                             ("corrupted_stone", [(0, (12, 11, 14)), (30, (30, 27, 32)), (70, (52, 46, 52)), (255, (86, 76, 82))], 47)):
        rng = random.Random(seed)
        models = []
        for look in range(3):
            if name == "corrupted_earth":
                out = earth_look(rng)
            else:
                img = np.array(Image.open(BLOCK / "rift/ashstone.png").convert("RGBA"))
                level = img[..., :3].max(-1).astype(float)
                out = np.dstack([ramp(level, base), np.full(level.shape, 255)]).astype(np.uint8)
                x = rng.randrange(2, 14)
                for y in range(rng.randrange(0, 4), rng.randrange(9, 16)):  # a thread of the red under it
                    out[y, x] = (96 + rng.randrange(60), 10, 8, 255)
                    step = rng.choice((-1, 0, 1))
                    out[y, max(0, min(15, x + step))] = (70, 8, 8, 255)
                    x = max(0, min(15, x + step))
            Image.fromarray(out, "RGBA").save(BLOCK / f"{name}_{look}.png")
            write(A / f"models/block/{name}_{look}.json", {"parent": "minecraft:block/cube_all",
                                                           "textures": {"all": S + f"block/{name}_{look}"}})
            models += [{"model": S + f"block/{name}_{look}", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]
        write(A / f"blockstates/{name}.json", {"variants": {"": models}})
        write(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": S + f"block/{name}_0"}})
        write(D / f"mechanical/loot_table/blocks/{name}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "condition": {"type": "minecraft:survives_explosion"},
            "entries": [{"type": "minecraft:item", "name": S + name}]}], "random_sequence": S + f"blocks/{name}"})


LANG = {
    "block.mechanical.rift_way_home": "The Way Home",
    "block.mechanical.stable_waystone": "Stable Waystone",
    "block.mechanical.corrupted_earth": "Corrupted Earth",
    "block.mechanical.corrupted_stone": "Corrupted Stone",
    "message.mechanical.rift.slain": "The Eye is blind. A steady stone rises where the Sunless One stood",
    "message.mechanical.rift.stable": "The Warden bows to you. The stone is stable: the Watch will not forget this",
    "message.mechanical.rift.reward": "The Warden lays two Stable Waystones in your hands. Set them where you will; they answer only to your tribe",
    "message.mechanical.rift.replaced": "The Warden finds you another stone. No more than two will ever answer you",
    "message.mechanical.rift.closed": "The stone lets nobody through any more",
    "message.mechanical.rift.fed": "The Eye has taken one. The stone's corruption grows: %s of %s",
    "message.mechanical.rift.torn_out": "Something tears you out of the Rift. The stone is failing",
    "chat.mechanical.warden.cannot_hold": "Warden: We cannot hold it any longer! Stay close to me, all of you",
    "message.mechanical.stable_waystone.wrong_world": "It will not stand in this world",
    "message.mechanical.stable_waystone.not_yours": "The stone does not know you",
    "message.mechanical.stable_waystone.too_many": "Two stones already answer your tribe",
    "message.mechanical.stable_waystone.alone": "It listens for the other stone, and hears nothing",
}


def data():
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update(LANG)
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    def tag(rel, values):
        file = D / rel
        old = json.loads(file.read_text(encoding="utf-8")) if file.exists() else {"values": []}
        new = [v for v in values if v not in old["values"]]
        if new:
            old["values"] += new
            write(file, old)

    tag("minecraft/tags/block/mineable/shovel.json", [S + "corrupted_earth"])
    tag("minecraft/tags/block/mineable/pickaxe.json", [S + "corrupted_stone"])
    for name in ("wither_immune", "dragon_immune", "features_cannot_replace"):
        tag(f"minecraft/tags/block/{name}.json", [S + "stable_waystone", S + "rift_way_home"])


if __name__ == "__main__":
    stable_stone()
    way_stones()
    rot()
    data()
    print("rift end ok")
