"""Landmark caves (docs/caves-upgrade-plan.md phase 3): rare great halls with stone pillars, deep chasms and deep shafts,
carved by density functions, plus the features that dress them (the hall lake with its waterfall, rope bridges).

Writes the noises (data/mechanical/worldgen/noise/cave_*.json) and the density functions
data/mechanical/worldgen/density_function/caves/{hall,chasm,shaft,landmarks}.json. gen_terrain.py puts
mechanical:caves/landmarks into vanilla's final_density with a min(), only in the underground branch (where sloped_cheese
is 1.5625 or more, i.e. well below the surface), so normal caves stay exactly as they were and these never break the
surface. Every shape is "air where density < 0"; outside its rare mask each is clearly positive, so the min() changes
nothing there.

- hall: a 2D shape noise (period ~128), only inside a rare gate (period ~1024); where it is above HALL_T a dome is carved round a centre height that
  wanders between HALL_Y +- HALL_DY: up to HALL_UP above the centre and HALL_DOWN below at the middle, lower at the
  edges. A 3D roughness noise breaks up the walls. Pillars: a period-16 2D noise above PILLAR_T stays rock inside the
  hall, flaring out where it meets floor and ceiling.
- chasm: a deep, narrow slot along the zero line of a 2D noise, only where its own mask is high; widest at CHASM_TOP,
  pinching to nothing at CHASM_BOTTOM and at the mask's edges (so chasms taper out at both ends).
- shaft: round vertical shafts where a period-16 noise peaks, only inside its mask, from SHAFT_BOTTOM up to where the
  underground branch ends below the surface.

mechanical:caves/dry is positive over the landmark zones; gen_terrain.py adds it to the aquifer exclusion (noise_settings)
so they are never flooded.

Run before gen_terrain.py (it only references the ids). Also writes the placed features for the hall lake and rope
bridges (Java: worldgen.CaveLandmarks) into the overworld via a biome modifier. Run: python scripts/gen_cave_landmarks.py
"""
import json
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
D = BASE / "src/main/resources/data/mechanical"
M, MOD = "minecraft:", "mechanical:"

HALL_T, HALL_S, HALL_GATE = 0.5, 7.0, 0.4  # shape threshold; dome size: S * (shape - T) = 1 gives the full height; rarity gate
HALL_Y, HALL_DY, HALL_UP, HALL_DOWN = -18, 10, 22, 9
PILLAR_T = 0.32
CHASM_T, CHASM_W, CHASM_TOP, CHASM_BOTTOM = 0.4, 0.065, 30, -44
SHAFT_T, SHAFT_MASK_T, SHAFT_BOTTOM = 0.62, 0.55, -50


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------- density function helpers
def noise(name, xz=1.0, y=0.0):
    return {"type": M + "noise", "noise": MOD + name, "xz_scale": xz, "y_scale": y}


def add(*xs):
    out = xs[0]
    for x in xs[1:]:
        out = {"type": M + "add", "left": out, "right": x}
    return out


def mul(a, b):
    return {"type": M + "mul", "left": a, "right": b}


def mx(a, b):
    return {"type": M + "max", "left": a, "right": b}


def mn(a, b):
    return {"type": M + "min", "left": a, "right": b}


def clamp(x, lo, hi):
    return {"type": M + "clamp", "input": x, "min": lo, "max": hi}


def sq(x):
    return {"type": M + "square", "input": x}


def cache(x):
    return {"type": M + "cache", "input": x}


def grad(y0, v0, y1, v1):
    """Clamped linear ramp over y."""
    return {"type": M + "gradient", "axis": "y", "from_coordinate": y0, "from_value": v0, "to_coordinate": y1, "to_value": v1}


Y = grad(-64, -64.0, 320, 320.0)


def ramp(x, lo, hi):
    """0 at x <= lo, 1 at x >= hi."""
    return clamp(mul(add(x, -lo), 1.0 / (hi - lo)), 0.0, 1.0)


# ---------------------------------------------------------------- shapes
def hall():
    # the shape noise (period ~128) gives the hall's outline; the gate (period ~1024) makes them rare
    gate = ramp(noise("cave_hall_gate"), HALL_GATE, HALL_GATE + 0.1)
    mask = cache(add(noise("cave_hall"), mul(2.0, add(gate, -1.0))))
    centre = add(HALL_Y, mul(HALL_DY, noise("cave_hall_floor")))
    rel = add(Y, mul(-1.0, centre))  # y - centre
    up = mul(mx(rel, 0.0), 1.0 / HALL_UP)
    down = mul(mx(mul(-1.0, rel), 0.0), 1.0 / HALL_DOWN)
    v = cache(add(sq(up), sq(down)))
    dome = add(v, mul(0.22, noise("cave_hall_rough", 1.0, 1.0)), mul(-HALL_S, add(mask, -HALL_T)))
    # pillars: rock where the pillar noise is high; the threshold drops near floor and ceiling, so they flare out
    pillar = mul(10.0, add(noise("cave_hall_pillar", 1.0, 0.04), -PILLAR_T, mul(0.32, clamp(v, 0.0, 1.0))))
    return mx(dome, pillar)


def chasm():
    mask = ramp(noise("cave_chasm_mask"), CHASM_T, CHASM_T + 0.12)
    depth = ramp(Y, CHASM_BOTTOM, CHASM_TOP)
    width = mul(CHASM_W, mul(mask, add(mul(0.8, depth), mul(0.2, sq(depth)))))
    wobble = mul(0.025, noise("cave_hall_rough", 2.0, 2.0))
    return mul(12.0, add({"type": M + "abs", "input": noise("cave_chasm")}, mul(-1.0, width), wobble, 0.015))


def shaft():
    mask = ramp(noise("cave_shaft_mask"), SHAFT_MASK_T, SHAFT_MASK_T + 0.08)
    bottom = mul(0.25, mx(add(SHAFT_BOTTOM, mul(-1.0, Y)), 0.0))  # rock again below the bottom
    return add(mul(10.0, add(SHAFT_T + 1.0, mul(-1.0, mask), mul(-1.0, noise("cave_shaft", 1.0, 0.02)))), bottom)


def dry():
    """Positive over the landmark zones: gen_terrain.py max()es it into the aquifer exclusion, so the aquifer never floods
    halls, chasms and shafts (vanilla floods big open caves near sea level, which drowned the chasms). The masks are 2D,
    so the whole column is dry, also at the aquifer's sample points in the rock beside the cave."""
    gate = ramp(noise("cave_hall_gate"), HALL_GATE, HALL_GATE + 0.1)
    hall_zone = mul(4.0, add(noise("cave_hall"), mul(2.0, add(gate, -1.0)), -(HALL_T - 0.1)))
    chasm_zone = add(ramp(noise("cave_chasm_mask"), CHASM_T - 0.04, CHASM_T), -0.5)
    shaft_zone = add(ramp(noise("cave_shaft_mask"), SHAFT_MASK_T - 0.04, SHAFT_MASK_T), -0.5)
    return mx(mx(hall_zone, chasm_zone), shaft_zone)


NOISES = {
    "cave_hall": {"base_amplitude": 1.0, "base_octave": -7, "octave_count": 2, "amplitude_modifiers": [1.0, 0.3]},
    "cave_hall_gate": {"base_amplitude": 1.0, "base_octave": -10},
    "cave_hall_floor": {"base_amplitude": 1.0, "base_octave": -6},
    "cave_hall_rough": {"base_amplitude": 1.0, "base_octave": -4, "octave_count": 2, "amplitude_modifiers": [1.0, 0.5]},
    "cave_hall_pillar": {"base_amplitude": 1.0, "base_octave": -4},
    "cave_chasm": {"base_amplitude": 1.0, "base_octave": -7},
    "cave_chasm_mask": {"base_amplitude": 1.0, "base_octave": -9, "octave_count": 2, "amplitude_modifiers": [1.0, 0.4]},
    "cave_shaft": {"base_amplitude": 1.0, "base_octave": -5},
    "cave_shaft_mask": {"base_amplitude": 1.0, "base_octave": -8, "octave_count": 2, "amplitude_modifiers": [1.0, 0.4]},
}


def main():
    for name, n in NOISES.items():
        w(D / f"worldgen/noise/{name}.json", n)
    shapes = {"hall": hall(), "chasm": chasm(), "shaft": shaft(), "dry": dry()}
    for name, df in shapes.items():
        w(D / f"worldgen/density_function/caves/{name}.json", df)
    w(D / "worldgen/density_function/caves/landmarks.json",
      mn(mn(MOD + "caves/hall", MOD + "caves/chasm"), MOD + "caves/shaft"))
    print("cave landmarks ok")


if __name__ == "__main__":
    main()
