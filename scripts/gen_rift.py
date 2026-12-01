"""The Rift (rift/Rift.java): the dimension, its biome and sounds, the Ichor sea, the Rift Grave block, lang and tags.
Textures of the grave are cut from the corrupt platform's, so run after gen_corrupt_waystone.py.
Run: python scripts/gen_rift.py
"""
import json
from pathlib import Path

import numpy as np
from PIL import Image

from gen_rift_sky import noise, ramp

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
S = "mechanical:"


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def dimension():
    never = {"can_set_spawn": "never", "can_sleep": "never", "destroy_on_use": True}
    write(D / "mechanical/dimension_type/rift.json", {
        "ambient_light": 0.35,
        "attributes": {
            "minecraft:gameplay/bed_rule": never,
            "minecraft:gameplay/straw_bed_rule": never,
            "minecraft:gameplay/respawn_anchor_works": False,
            "minecraft:visual/ambient_light_color": "#3a1416",
            # every lamp, fire and glowing pane in the Rift throws a red-orange light
            "minecraft:visual/block_light_tint": "#ff6a3a",
            "minecraft:visual/fog_color": "#2a0604",
            # far off: the sky (client/RiftSky) is geometry in the world and must not drown in it
            "minecraft:visual/fog_start_distance": 600.0,
            "minecraft:visual/fog_end_distance": 900.0,
            "minecraft:visual/sky_color": "#2a0508",
            "minecraft:visual/sky_light_color": "#ff9084",
        },
        "coordinate_scale": 1.0,
        "has_ceiling": False,
        "has_ender_dragon_fight": False,
        "has_fixed_time": True,
        "has_skylight": True,
        "height": 320,
        "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 320,
        "min_y": 0,
        "monster_spawn_block_light_limit": 0,
        "monster_spawn_light_level": 0,
        "skybox": "none",
    })
    # an empty world: every island is built by code
    write(D / "mechanical/dimension/rift.json", {"type": S + "rift", "generator": {"type": "minecraft:flat", "settings": {
        "biome": S + "rift", "features": False, "lakes": False, "structure_overrides": [],
        # the Ichor sea, its surface at y 32 (Rift.SEA)
        "layers": [{"block": "minecraft:air", "height": 24}, {"block": S + "ichor", "height": 8}]}}})
    write(D / "mechanical/worldgen/biome/rift.json", {
        "attributes": {
            "minecraft:gameplay/natural_mob_spawns": {"argument": {"spawn_costs": {}, "spawns_by_category": {}}, "modifier": "overlay"},
            # the game's own sounds: a deep rumbling that never stops, voices now and then, and rarely music
            "minecraft:audio/ambient_sounds": {
                "loop": "minecraft:ambient.basalt_deltas.loop",
                "additions": {"sound": "minecraft:ambient.soul_sand_valley.additions", "tick_chance": 0.004},
                "mood": {"sound": "minecraft:ambient.nether_wastes.mood", "tick_delay": 3000, "block_search_extent": 8, "offset": 2.0}},
            "minecraft:audio/background_music": {"default": {"sound": "minecraft:music.nether.soul_sand_valley",
                                                             "min_delay": 8000, "max_delay": 20000}},
            "minecraft:visual/ambient_particles": [{"particle": {"type": "minecraft:ash"}, "probability": 0.006}]},
        "carvers": [], "downfall": 0.0, "effects": {"water_color": "#5a0a10"}, "features": [],
        "has_precipitation": False, "temperature": 0.8,
    })


def ichor():
    """Black blood: slow dark swells, and here and there a bright vein crawling through. Four kinds that share their edges
    (so they lie together without seams); most of the sea is the calm kinds, or its pattern would show as wallpaper."""
    n, frames = 16, 32
    rng = np.random.default_rng(96)

    def field(grid, du, dv):
        c = grid.shape[0]
        y, x = np.mgrid[0:n, 0:n] / n
        return noise((x + du) * c, (y + dv) * c, c, grid)

    slow, fine = rng.random((2, 2)), rng.random((4, 4))
    y, x = np.mgrid[0:n, 0:n]
    inside = np.clip((np.minimum.reduce([x, y, n - 1 - x, n - 1 - y]) - 1) / 4, 0, 1)  # 0 at the edges
    # how brightly each kind's own veins burn
    for kind, burn in enumerate((0.0, 0.0, 1.0, 0.7)):
        own, seam = rng.random((5, 5)), rng.random((4, 4))
        body, glow = [], []
        for f in range(frames):
            t = f / frames
            d = 0.6 * field(slow, t, 0) + 0.4 * field(fine, -t, t) + (field(own, 0, t) - 0.5) * 0.45 * inside
            vein = np.clip(1 - np.abs(field(seam, t, -t) - 0.5) / 0.07, 0, 1) * inside * burn
            col = ramp(d, [(0, (30, 1, 4)), (0.4, (46, 2, 5)), (0.62, (62, 4, 7)), (1, (80, 7, 8))])
            col = col + vein[..., None] * np.array((88, 8, 2))
            body.append(Image.fromarray(np.dstack([col, np.full((n, n), 255)]).clip(0, 255).astype(np.uint8), "RGBA"))
            hot = ramp(vein, [(0, (120, 6, 2)), (1, (255, 70, 20))])
            glow.append(Image.fromarray(np.dstack([hot, np.where(vein > 0.45, vein * 190, 0)]).clip(0, 255).astype(np.uint8), "RGBA"))
        for name, strip in (("ichor", body), ("ichor_glow", glow)):
            sheet = Image.new("RGBA", (n, n * frames))
            for i, im in enumerate(strip):
                sheet.paste(im, (0, i * n))
            path = A / f"textures/block/{name}_{kind}.png"
            sheet.save(path)
            write(Path(str(path) + ".mcmeta"), {"animation": {"frametime": 5, "interpolate": True}})
        faces = ("up", "down", "north", "south", "east", "west")
        write(A / f"models/block/ichor_{kind}.json", {"parent": "minecraft:block/block", "textures": {
            "particle": f"{S}block/ichor_{kind}", "all": f"{S}block/ichor_{kind}", "glow": f"{S}block/ichor_glow_{kind}"},
            "elements": [
                {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {d: {"texture": "#all", "cullface": d} for d in faces}},
                {"from": [0, 16.01, 0], "to": [16, 16.01, 16], "light_emission": 15, "shade": False,
                 "faces": {"up": {"texture": "#glow", "uv": [0, 0, 16, 16], "cullface": "up"}}}]})
    write(A / "blockstates/ichor.json", {"variants": {"": [{"model": f"{S}block/ichor_{k}", "weight": w}
                                                        for k, w in enumerate((12, 10, 1, 2))]}})
    write(D / "mechanical/damage_type/ichor.json", {"message_id": "mechanical.ichor", "exhaustion": 0.1, "scaling": "never"})


def grave():
    def cuboid(frm, to, tex):
        return {"from": frm, "to": to, "faces": {d: {"texture": tex} for d in ("up", "down", "north", "south", "east", "west")}}

    glow = {"from": [4, 2, 5.98], "to": [12, 14, 5.98], "light_emission": 15, "shade": False,
            "faces": {"north": {"texture": "#glow", "uv": [4, 2, 12, 14]}}}
    back = {"from": [4, 2, 10.02], "to": [12, 14, 10.02], "light_emission": 15, "shade": False,
            "faces": {"south": {"texture": "#glow", "uv": [4, 2, 12, 14]}}}
    write(A / "models/block/rift_grave.json", {"parent": "minecraft:block/block", "textures": {
        "particle": S + "block/corrupt_tile", "stone": S + "block/corrupt_tile", "glow": S + "block/corrupt_rune_glow_1"},
        "elements": [cuboid([2, 0, 3], [14, 2, 13], "#stone"), cuboid([3, 2, 6], [13, 14, 10], "#stone"),
                     cuboid([4.5, 14, 6], [11.5, 16, 10], "#stone"), glow, back]})
    write(A / "blockstates/rift_grave.json", {"variants": {"": {"model": S + "block/rift_grave"}}})
    write(A / "items/rift_grave.json", {"model": {"type": "minecraft:model", "model": S + "block/rift_grave"}})


LANG = {
    "block.mechanical.rift_grave": "Rift Grave",
    "block.mechanical.ichor": "Ichor",
    "death.attack.mechanical.ichor": "%1$s was swallowed by the Ichor",
    "message.mechanical.rift.confirm": "Beyond the stone there is no way back, except through death. Touch it again to step through",
    "gui.mechanical.rift.arrival": "THE RIFT",
    "gui.mechanical.rift.arrival.sub": "The Eye sees you",
    "message.mechanical.rift.entered": "The stone closes behind you. Nothing here will let you leave",
    "message.mechanical.rift.will": "A dark will stays your hand",
    "message.mechanical.rift.held": "A dark will holds you here",
    "message.mechanical.rift.pulled": "The island will not let you go",
    "message.mechanical.rift.buried": "What you carried lies in a Rift Grave by the stone you entered, at %s %s %s",
    "message.mechanical.rift.not_yours": "Nothing in this grave is yours",
    "message.mechanical.rift.shaders_off": "The Rift puts out your shaders. They come back when you leave",
    "message.mechanical.rift.clan_locked": "No tribe bond can be tied or cut while the Rift holds one of you",
}


def data():
    tags = [(f"minecraft/tags/block/{n}", S + b) for n in ("wither_immune", "dragon_immune", "features_cannot_replace")
            for b in ("rift_grave", "ichor")]
    tags.append(("minecraft/tags/damage_type/bypasses_armor", S + "ichor"))
    for name, value in tags:
        path = D / f"{name}.json"
        tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
        if value not in tag["values"]:
            tag["values"].append(value)
            write(path, tag)
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update(LANG)
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    dimension()
    ichor()
    grave()
    data()
    print("rift ok")
