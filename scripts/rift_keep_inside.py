"""The inside of the Black Keep (docs/corrupt-dimension-plan.md phase 5), for scripts/gen_rift_island.py: the road from
the Keep Gate through the Great Hall, past the treasury, up the East Tower, over the High Bridge, round the Great Tower
and up into the Throne of the Eye. Coordinates are the island map's.
"""
import math

HALL = (-70, 414, -24, 462)
EAST_TOWER = (66, 506)
GREAT_TOWER = (0, 540)
THRONE_FLOOR = 180


def helix(centre, radius, a0, a1, h0, h1, step=12):
    """Points of a rising round way from angle a0 to a1 (degrees, 0 east, 90 north); radius may depend on the height."""
    out = []
    for i in range(step + 1):
        t = i / step
        a, h = math.radians(a0 + (a1 - a0) * t), h0 + (h1 - h0) * t
        r = radius(h) if callable(radius) else radius
        out.append((centre[0] + math.cos(a) * r, centre[1] + math.sin(a) * r, h))
    return out


def great_hall(isle):
    """A pillared hall under a high roof; the floor climbs in broad steps towards its far end."""
    c, plan, w = isle.c, isle.plan, isle.w
    x0, z0, x1, z1 = HALL
    level = lambda z: int(66 + max(0, z - z0 - 4) * 0.2)
    for z in range(z0 + 2, z1 - 1):
        plan.fill(x0 + 2, z, 62, x1 - 2, z, level(z), "riftbrick")
        plan.fill(x0 + 2, z, level(z), x1 - 2, z, level(z), "tiles")
        plan.fill(-49, z, level(z), -43, z, level(z), "mosaic")  # the long carpet of the Eye
        plan.fill(x0 + 2, z, level(z) + 1, x1 - 2, z, 104, None)
    for z in range(z0 + 6, z1 - 4, 9):
        for x in (x0 + 9, x1 - 9):
            gx, gy, gz = plan.at(x, z, level(z) + 1)
            c.pillar(w, gx, gz, gy, plan.at(x, z, 104)[1], False)
            plan.set(x, z, level(z) + 1, "chiseled")
            bx, by, bz = plan.at(x, z - 1, level(z) + 17)
            c.banner(w, bx, by, bz, 10, "s")
            sx = x + (1 if x < -47 else -1)
            plan.set(sx, z, level(z) + 5, "sconce_" + ("e" if x < -47 else "w"))
            plan.light(sx, z, level(z) + 6, c.WARM, 14)
        for x in (-53, -39):  # lanterns on long chains out of the dark of the roof
            plan.fill(x, z, level(z) + 12, x, z, 104, "chain")
            plan.set(x, z, level(z) + 11, "hanging_lantern")
            plan.light(x, z, level(z) + 10, c.WARM, 13)
    for z in range(z0 + 10, z1 - 6, 9):
        for x in (x0 + 4, x1 - 4):
            plan.set(x, z, level(z) + 1, "skulls" if (x + z) % 2 else "candles")


def treasury(isle):
    """The treasury: heaps of old gilt, and the reliquary where the Warden's Lost Sigil lies."""
    c, plan, w = isle.c, isle.plan, isle.w
    floor = 71
    plan.fill(-91, 432, 62, -73, 454, floor, "riftbrick")
    plan.fill(-89, 434, floor, -75, 452, floor, "tiles")
    plan.fill(-89, 434, floor + 1, -75, 452, floor + 12, None)
    plan.fill(-75, 440, floor + 1, -68, 446, floor + 6, None)  # through to the Great Hall
    plan.fill(-75, 440, 62, -68, 446, floor, "riftbrick")
    for _ in range(38):
        x, z = isle.rng.randrange(-89, -74), isle.rng.choice((434, 435, 436, 450, 451, 452))
        for h in range(floor + 1, floor + 1 + isle.rng.randrange(1, 4)):
            plan.set(x, z, h, "gilt")
    for x, z in ((-87, 443), (-87, 438), (-87, 448)):
        gx, gy, gz = plan.at(x, z, floor + 1)
        c.reliquary(w, gx, gy, gz)
    for x, z in ((-89, 434), (-89, 452), (-76, 434), (-76, 452)):
        plan.set(x, z, floor + 5, "brazier")
        plan.light(x, z, floor + 7, c.EMBER, 13)


def east_tower(isle):
    """Hollow where the way climbs it: a stair winding up round a shaft, lit by slit windows and lamps."""
    c, plan = isle.c, isle.plan
    cx, cz = EAST_TOWER
    for dx in range(-12, 13):
        for dz in range(-12, 13):
            if math.hypot(dx, dz) <= 11.6:
                plan.fill(cx + dx, cz + dz, 111, cx + dx, cz + dz, 142, None)
                plan.set(cx + dx, cz + dz, 110, "tiles")
    plan.fill(cx - 1, cz - 1, 111, cx + 1, cz + 1, 142, "pillar")
    for k in range(10):
        a = math.radians(k * 72)
        x, z, h = cx + round(math.cos(a) * 11), cz + round(math.sin(a) * 11), 114 + k * 3
        plan.set(x, z, h, "lantern")
        plan.light(x, z, h, c.WARM, 12)


def throne(isle):
    """The arena on the Great Tower: open to the Eye, a ring of pillars to hide behind, the throne to the north."""
    c, plan, w, rng = isle.c, isle.plan, isle.w, isle.rng
    cx, cz = GREAT_TOWER
    top = THRONE_FLOOR
    for dx in range(-34, 35):
        for dz in range(-34, 35):
            r = math.hypot(dx, dz)
            if r <= 34:
                ring = int(r)
                plan.set(cx + dx, cz + dz, top, "chiseled" if ring in (12, 33) else "arcade" if ring == 22 else
                         "mosaic" if ring < 12 else "eyestone" if ring in (13, 21, 23) else "tiles")
                plan.fill(cx + dx, cz + dz, top + 1, cx + dx, cz + dz, top + 14, None)
    for k in range(8):  # the pillars of the fight
        a = math.radians(k * 45 + 22.5)
        x, z = cx + round(math.cos(a) * 25), cz + round(math.sin(a) * 25)
        for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            gx, gy, gz = plan.at(x + dx, z + dz, top + 1)
            c.pillar(w, gx, gz, gy, gy + 12, False)
            plan.set(x + dx, z + dz, top + 14, "chiseled")
        plan.set(x, z, top + 15, "brazier")
        plan.light(x, z, top + 17, c.EMBER, 15)
        bx, by, bz = plan.at(x, z - 2, top + 11)
        c.banner(w, bx, by, bz, 7, "s")
    for k, half in enumerate((9, 7, 5)):  # the dais
        plan.fill(cx - half, cz + 20 + k * 2, top + 1 + k, cx + half, cz + 31, top + 1 + k, "riftbrick")
        plan.fill(cx - half, cz + 20 + k * 2, top + 1 + k, cx + half, cz + 20 + k * 2, top + 1 + k, "stair_n")
    seat = top + 4
    plan.fill(cx - 3, cz + 27, seat, cx + 3, cz + 29, seat + 1, "eyestone")
    plan.fill(cx - 3, cz + 30, seat, cx + 3, cz + 31, seat + 12, "eyestone")
    plan.fill(cx - 3, cz + 30, seat + 12, cx + 3, cz + 30, seat + 12, "arcade")
    for dx, high in ((-4, 9), (4, 9), (-2, 15), (2, 15), (0, 18)):
        gx, gy, gz = plan.at(cx + dx, cz + 31, seat)
        c.pillar(w, gx, gz, gy, gy + high, False)
    for side in (-1, 1):
        plan.fill(cx + side * 3, cz + 27, seat + 2, cx + side * 3, cz + 29, seat + 3, "iron")
        plan.set(cx + side * 8, cz + 24, top + 3, "brazier")
        plan.light(cx + side * 8, cz + 24, top + 5, c.EMBER, 14)
    plan.light(cx, cz + 22, top + 6, c.RED_LIGHT, 15)
    gx, gy, gz = plan.at(cx + 12, cz + 22, top + 1)
    c.reliquary(w, gx, gy, gz)
    for _ in range(70):
        a, r = rng.uniform(0, math.tau), rng.uniform(26, 32)
        x, z = cx + round(math.cos(a) * r), cz + round(math.sin(a) * r)
        gx, gy, gz = plan.at(x, z, top + 1)
        if c.free(w, gx, gy, gz):
            w.set(gx, gy, gz, rng.choice(("skull", "skulls", "rubble", "crystal")))
    for dx in range(-24, 25, 12):
        plan.light(cx + dx, cz - 6, top + 3, c.RED_LIGHT, 13)


def way_through(isle):
    """Lays the road and returns the places on it that must be walkable."""
    lay = isle.lay
    great_hall(isle)
    treasury(isle)
    east_tower(isle)
    # in at the gate, across the outer bailey and in at the south door of the Great Hall
    cells = lay([(0, 404, 62), (-20, 400, 63), (-46, 406, 65), (-46, 418, 66)], 3.0, under=3)
    cells.update(lay([(-46, 418, 66), (-46, 438, 71)], 3.0))
    lay([(-46, 440, 71), (-62, 443, 71), (-82, 443, 71)], 2.0)
    # out through the hall's east wall and up the ramps of the inner ward
    climb = [(-46, 438, 71), (-30, 448, 75), (-8, 454, 84), (22, 458, 91), (40, 466, 97), (52, 480, 106),
             (62, 490, 112), (64, 498, 112)]
    cells.update(lay(climb, 2.6, under=24))
    # up inside the East Tower, and out of it onto the High Bridge
    cells.update(lay([(64, 498, 112)] + helix(EAST_TOWER, 7.0, 255, 150 + 360, 112, 127, 24)
                     + [(54, 512, 128)], 2.0))
    bridge = [(54, 512, 128), (40, 515, 128), (29, 519, 128)]
    cells.update(lay(bridge, 2.4))
    # a ledge winding round the Great Tower, then a last stair in under the arena's rim
    cx, cz = GREAT_TOWER
    wide = lambda h: 36.0 if h < 143 else 33.0 if h < 165 else 29.5
    start = math.degrees(math.atan2(519 - cz, 29 - cx))
    ledge = [(29, 519, 128)] + helix(GREAT_TOWER, wide, start, 360, 129, 171.5, 40)
    cells.update(lay(ledge, 2.4))
    isle.railings(cells)
    throne(isle)
    lay([ledge[-1], (cx + 27, cz, 172), (cx + 9, cz, THRONE_FLOOR), (cx, cz, THRONE_FLOOR)], 2.2)
    return {"Great Hall": (-46, 436), "treasury": (-80, 443), "foot of the East Tower": (62, 492),
            "High Bridge": (40, 515), "Throne of the Eye": (0, 540)}, {"Throne of the Eye": THRONE_FLOOR}
