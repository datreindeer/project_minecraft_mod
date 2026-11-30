"""The Rift (rift/Rift.java), phase 1: the dimension and its biome, the Rift Grave block, lang and tags.
Textures of the grave are cut from the corrupt platform's, so run after gen_corrupt_waystone.py.
Run: python scripts/gen_rift.py
"""
import json
from pathlib import Path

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
        "ambient_light": 0.3,
        "attributes": {
            "minecraft:gameplay/bed_rule": never,
            "minecraft:gameplay/straw_bed_rule": never,
            "minecraft:gameplay/respawn_anchor_works": False,
            "minecraft:visual/ambient_light_color": "#3a1416",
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
        "height": 256,
        "infiniburn": "#minecraft:infiniburn_overworld",
        "logical_height": 256,
        "min_y": 0,
        "monster_spawn_block_light_limit": 0,
        "monster_spawn_light_level": 0,
        "skybox": "none",
    })
    # an empty world: every island is built by code. rift_end is the sky prototype's second candidate (Rift.END_LOOK)
    for name in ("rift", "rift_end"):
        write(D / f"mechanical/dimension/{name}.json", {"type": S + "rift", "generator": {"type": "minecraft:flat", "settings": {
            "biome": S + "rift", "features": False, "lakes": False, "layers": [{"block": "minecraft:air", "height": 1}],
            "structure_overrides": []}}})
    write(D / "mechanical/worldgen/biome/rift.json", {
        "attributes": {"minecraft:gameplay/natural_mob_spawns": {
            "argument": {"spawn_costs": {}, "spawns_by_category": {}}, "modifier": "overlay"}},
        "carvers": [], "downfall": 0.0, "effects": {"water_color": "#5a0a10"}, "features": [],
        "has_precipitation": False, "temperature": 0.8,
    })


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
    "message.mechanical.rift.confirm": "Beyond the stone there is no way back, except through death. Touch it again to step through",
    "message.mechanical.rift.entered": "The stone closes behind you. Nothing here will let you leave",
    "message.mechanical.rift.will": "A dark will stays your hand",
    "message.mechanical.rift.held": "A dark will holds you here",
    "message.mechanical.rift.pulled": "The island will not let you go",
    "message.mechanical.rift.buried": "What you carried lies in a Rift Grave by the stone you entered, at %s %s %s",
    "message.mechanical.rift.not_yours": "Nothing in this grave is yours",
    "message.mechanical.rift.clan_locked": "No tribe bond can be tied or cut while the Rift holds one of you",
}


def data():
    for n in ("wither_immune", "dragon_immune", "features_cannot_replace"):
        path = D / f"minecraft/tags/block/{n}.json"
        tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
        if S + "rift_grave" not in tag["values"]:
            tag["values"].append(S + "rift_grave")
            write(path, tag)
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update(LANG)
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    dimension()
    grave()
    data()
    print("rift ok")
