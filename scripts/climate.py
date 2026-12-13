"""Temperature and downfall of every overworld land biome, and the check that a plant's home biomes (fruit_homes.py) fit
its climate window. Used by gen_flora.py and gen_tropics.py."""
import glob
import json
import zipfile
from pathlib import Path
from fruit_homes import HOMES

ROOT = Path(__file__).resolve().parent.parent
D = ROOT / "src/main/resources/data"
S = "mechanical:"


def read(path, default):
    return json.loads(path.read_text(encoding="utf-8")) if path.exists() else default


# ---------------------------------------------------------------- climate of every land biome
jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[0])
NOT_LAND = ("ocean", "river", "caves", "deep_dark", "mushroom", "peaks", "ice_spikes", "beach")
CLIMATE = {}
for b in json.loads(jar.read("data/minecraft/tags/worldgen/biome/is_overworld.json"))["values"]:
    if any(n in b for n in NOT_LAND):
        continue
    j = json.loads(jar.read(f"data/minecraft/worldgen/biome/{b.split(':')[1]}.json"))
    CLIMATE[b] = (j["temperature"], j["downfall"])
MOD_SURFACE = ["deciduous_forest", "hazel_meadow", "willow_fen", "pine_heath", "chalk_downs", "peat_bog", "slate_highlands",
               "soapstone_valley", "limestone_karst", "marble_gorge", "ochre_badlands", "basalt_coast", "shingle_beach", "reed_delta",
               "glacial_moraine", "gypsum_flats", "mammoth_steppe"]  # not the Scorched Barrens: burnt ground, its own plants
for b in MOD_SURFACE:
    j = read(D / f"mechanical/worldgen/biome/{b}.json", None)
    CLIMATE[S + b] = (j["temperature"], j["downfall"])


def climate(tmin, tmax, dmin=0.0, dmax=1.0, minus=()):
    return sorted(b for b, (t, d) in CLIMATE.items() if tmin <= t <= tmax and dmin <= d <= dmax and b.split(":")[1] not in minus)


def homes(name, tmin, tmax, dmin, dmax):
    """HOMES[name], checked against the plant's climate window."""
    off = set(HOMES[name]) - set(climate(tmin, tmax, dmin, dmax))
    assert not off, f"{name}: outside its climate window: {sorted(off)}"
    return HOMES[name]
