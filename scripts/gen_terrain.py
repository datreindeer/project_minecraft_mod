"""Terrain shape: hands vanilla's overworld router to the region engine (docs/region-engine-plan.md).

Reads vanilla's JSON from the Minecraft jar and writes our versions to
data/minecraft/worldgen/density_function/overworld/:

- offset, factor, jaggedness (terrain) and continents, erosion, ridges, temperature, vegetation (climate): each is a
  mechanical:region density function (com.mechanical.worldgen.region.RegionDensity) with its "value". The height,
  mountain chains, erosion, coasts and climate all come from the region engine; vanilla's blending wrappers stay, so
  chunk blending still works. Everything that reads these functions (depth, sloped_cheese, the biome source, aquifers,
  the mod's climate samplers) follows.
- mechanical:flatness (data/mechanical/worldgen/density_function/flatness.json): 0..1, how flat the ground looks for
  its climate; no longer shapes terrain, kept for TerrainMap's statistics.
- final_density.json: the landmark caves (mechanical:caves/landmarks, gen_cave_landmarks.py) are min()ed into the
  underground cave branch.
- noise_settings/overworld.json: vanilla's, with mechanical:caves/dry max()ed into the aquifer exclusion, so the landmark
  caves are never flooded. gen_deep.py (after this) finishes it and copies it to large_biomes.json, so the Large
  Biomes world type gets the same world (plan decision 13).
- final_density.json and preliminary_surface_level.json: vanilla's top slide (terrain squeezed out between y 240 and 256)
  moves up to TOP_SLIDE so peaks can reach ~290.

- caves/entrances.json: vanilla's cave entrances, none round the Capital (write_entrances).

Place it after gen_world_biomes in the chain (no other generator writes these files).
"""
import json
import zipfile
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
JAR = BASE / "build/moddev/artifacts/minecraft-patched-26.3.0.95-merged.jar"
OUT = BASE / "src/main/resources/data/minecraft/worldgen/density_function/overworld"
DF = "data/minecraft/worldgen/density_function/overworld/"
OWN = BASE / "src/main/resources/data/mechanical/worldgen/density_function/flatness.json"
TOP_SLIDE = (272, 296)  # vanilla (240, 256)
LANDMARKS = "mechanical:caves/landmarks"  # great halls, chasms and shafts (gen_cave_landmarks.py)
DRY = "mechanical:caves/dry"  # ... kept dry by the aquifer
NOISE_SETTINGS = BASE / "src/main/resources/data/minecraft/worldgen/noise_settings/overworld.json"
CLIMATE = ("continents", "erosion", "ridges", "temperature", "vegetation")


def region(value):
    return {"type": "mechanical:region", "value": value}


def pts(points):
    return [{"derivative": d, "location": p, "value": v} for p, v, d in points]


def spline(coord, points):
    return {"coordinate": coord, "points": points}


def flatness():
    hum = {"type": "minecraft:spline", "spline": spline("minecraft:overworld/vegetation", pts([(-0.15, 1.0, 0), (-0.05, 0.0, 0)]))}
    hot = {"type": "minecraft:spline", "spline": spline("minecraft:overworld/temperature", pts([(0.5, 0.0, 0), (0.6, 1.0, 0)]))}
    # the frozen band's drier part (Snowy Plains, Mammoth Steppe, Ice Spikes; Snowy Taiga is wetter, from 0.1)
    cold = {"type": "minecraft:mul",
            "left": {"type": "minecraft:spline", "spline": spline("minecraft:overworld/temperature", pts([(-0.5, 1.0, 0), (-0.42, 0.0, 0)]))},
            "right": {"type": "minecraft:spline", "spline": spline("minecraft:overworld/vegetation", pts([(0.06, 1.0, 0), (0.12, 0.0, 0)]))}}
    # warm and dry: Savanna right up to its wet edge (humidity -0.1)
    warm = {"type": "minecraft:mul",
            "left": {"type": "minecraft:spline", "spline": spline("minecraft:overworld/temperature", pts([(0.15, 0.0, 0), (0.22, 1.0, 0)]))},
            "right": {"type": "minecraft:spline", "spline": spline("minecraft:overworld/vegetation", pts([(-0.1, 1.0, 0), (-0.04, 0.0, 0)]))}}
    mx = lambda a, b: {"type": "minecraft:max", "left": a, "right": b}
    return {"type": "minecraft:cache", "input": {"type": "minecraft:mul", "left": mx(mx(hum, warm), mx(hot, cold)), "right": gate()}}


def gate():
    """Where ground may flatten at all: lowland and plateaus (erosion above -0.36) and the valley floors between mountains (pv below -0.3)."""
    return {"type": "minecraft:max",
            "left": {"type": "minecraft:spline", "spline": spline("minecraft:overworld/erosion", pts([(-0.42, 0.0, 0), (-0.36, 1.0, 0)]))},
            "right": {"type": "minecraft:spline", "spline": spline("minecraft:overworld/ridges_folded", pts([(-0.4, 1.0, 0), (-0.15, 0.0, 0)]))}}


def top_slide(node):
    """Moves the gradient that squeezes terrain out at the top (240 -> 256) to TOP_SLIDE; returns how many were moved."""
    n = 0
    if isinstance(node, dict):
        if node.get("type") == "minecraft:gradient" and node.get("from_coordinate") == 240 and node.get("to_coordinate") == 256:
            node["from_coordinate"], node["to_coordinate"] = TOP_SLIDE
            n += 1
        for v in node.values():
            n += top_slide(v)
    elif isinstance(node, list):
        for v in node:
            n += top_slide(v)
    return n


def landmarks(node):
    """Carves the landmark caves (gen_cave_landmarks.py) into the underground branch of final_density: the range_choice on
    sloped_cheese whose out-of-range side is vanilla's cave mix. Returns how many were changed."""
    n = 0
    if isinstance(node, dict):
        if node.get("type") == "minecraft:range_choice" and node.get("input") == "minecraft:overworld/sloped_cheese":
            node["when_out_of_range"] = {"type": "minecraft:min", "left": node["when_out_of_range"], "right": LANDMARKS}
            return 1
        for v in node.values():
            n += landmarks(v)
    elif isinstance(node, list):
        for v in node:
            n += landmarks(v)
    return n


def blended(doc, value):
    """Vanilla's offset/factor/jaggedness are cache(lerp(blend_alpha, <blend value>, <spline>)): swap in the engine."""
    lerp = doc["input"]
    assert doc["type"] == "minecraft:cache" and lerp["type"] == "minecraft:lerp", value
    lerp["second"] = region(value)
    return doc


def write_entrances():
    """caves/entrances.json: vanilla's, max()ed with the engine's capital_rock (rock over the Capital's laid land and the
    slope round its walls, no effect elsewhere), so no cave entrance breaks open beside the Capital's walls."""
    with zipfile.ZipFile(JAR) as jar:
        doc = json.loads(jar.read(DF + "caves/entrances.json"))
    doc = {"type": "minecraft:max", "left": doc, "right": region("capital_rock")}
    (OUT / "caves").mkdir(parents=True, exist_ok=True)
    (OUT / "caves/entrances.json").write_text(json.dumps(doc, indent=2) + "\n", encoding="utf-8")


def main():
    with zipfile.ZipFile(JAR) as jar:
        read = lambda name: json.loads(jar.read(DF + name + ".json"))
        out = {name: blended(read(name), name) for name in ("offset", "factor", "jaggedness")}
        for name in CLIMATE:
            out[name] = {"type": "minecraft:cache", "input": region(name)}
        for name in ("final_density", "preliminary_surface_level"):
            doc = read(name)
            assert top_slide(doc) == 1, name
            if name == "final_density":
                assert landmarks(doc) == 1
            out[name] = doc
        # the aquifer leaves the landmark caves dry (gen_cave_landmarks.dry)
        settings = json.loads(jar.read("data/minecraft/worldgen/noise_settings/overworld.json"))
        settings["aquifers"]["exclusion"] = {"type": "minecraft:max", "left": settings["aquifers"]["exclusion"], "right": DRY}
        NOISE_SETTINGS.parent.mkdir(parents=True, exist_ok=True)
        NOISE_SETTINGS.write_text(json.dumps(settings, indent=2) + "\n", encoding="utf-8")
    OUT.mkdir(parents=True, exist_ok=True)
    for name, doc in out.items():
        (OUT / f"{name}.json").write_text(json.dumps(doc, indent=2) + "\n", encoding="utf-8")
    write_entrances()
    OWN.parent.mkdir(parents=True, exist_ok=True)
    OWN.write_text(json.dumps(flatness(), indent=2) + "\n", encoding="utf-8")
    print("gen_terrain: wrote", ", ".join(out), "to", OUT.relative_to(BASE), "and", OWN.relative_to(BASE))


if __name__ == "__main__":
    main()
