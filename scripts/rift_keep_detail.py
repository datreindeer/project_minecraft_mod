"""The Black Keep's architecture (scripts/rift_keep.py): pale dressings, corbels, turrets, dormers, rose windows,
niches, gargoyles and the maw of the gate. Each function takes the Plan, whose coordinates are the island's.
"""
import math


def ring(plan, x, z, r, h, name, every=1, reach=1.2, inner=0.2):
    """A course round a tower: the cells just outside radius r."""
    for dx in range(-int(r) - 2, int(r) + 3):
        for dz in range(-int(r) - 2, int(r) + 3):
            if r + inner < math.hypot(dx, dz) <= r + reach and (every == 1 or (dx + dz) % every == 0):
                plan.set(x + dx, z + dz, h, name)


def dress_tower(plan, x, z, r, h0, h1, spire):
    """Everything that keeps a round tower from being a tube of brick."""
    if r < 3:
        for h in range(int(h1) - 1, int(h0) + 2, -9):
            ring(plan, x, z, r, h, "trim")
        plan.set(x, z, h1 + spire + 2, "gilt")
        return
    top = int(h1)
    # string courses every storey and a half, the highest ones doubled
    for h in range(top - 16, int(h0) + 8, -22):
        ring(plan, x, z, r, h, "trim")
    ring(plan, x, z, r, top - 2, "trim", every=2, reach=1.4)  # the corbel table under the crown
    ring(plan, x, z, r + 1, top + 3, "trim", every=2, reach=0.4, inner=-0.8)  # caps on the merlons
    faces = ((0, -1), (-1, 0), (1, 0))
    base = plan.sea + int(h0)
    for y in range(base, plan.sea + top - 3):  # pale surrounds with a pointed hood round every slit window
        if y % 9 != 4:
            continue
        h = y - plan.sea
        if h <= h0:
            continue
        for fx, fz in faces:
            sx, sz = (1, 0) if fz else (0, 1)
            wx, wz = x + fx * (r + 1), z + fz * (r + 1)
            for side in (-1, 1):
                for dh in range(0, 3):
                    plan.set(wx + side * sx, wz + side * sz, h + dh, "trim")
            plan.set(wx, wz, h + 3, "trim")
    if r >= 5:
        for k in range(4):  # corbelled turrets at the shoulders
            a = math.radians(k * 90 + 45)
            bx, bz = x + math.cos(a) * (r + 1.5), z + math.sin(a) * (r + 1.5)
            for step in range(4):
                plan.fill(bx - step / 2, bz - step / 2, top - 15 + step, bx + step / 2, bz + step / 2,
                          top - 15 + step, "trim")
            plan.plain_tower(bx, bz, 2, top - 11, top + 3, int(spire * 0.45))
            plan.set(bx, bz, top + 4 + int(spire * 0.45) + 2, "gilt")
            ring(plan, bx, bz, 2, top - 4, "trim")
    if spire >= 20:  # dormers with a lit window, a third of the way up the roof
        up = int(spire * 0.2)
        reach = (r - 0.2) * (1 - up / spire) + 1
        for fx, fz in faces:
            wx, wz = round(x + fx * reach), round(z + fz * reach)
            sx, sz = (1, 0) if fz else (0, 1)
            plan.set(wx, wz, top + 2 + up, "window")
            plan.set(wx, wz, top + 3 + up, "window_top")
            for side in (-1, 1):
                for dh in range(2):
                    plan.set(wx + side * sx, wz + side * sz, top + 2 + up + dh, "trim")
            plan.set(wx, wz, top + 4 + up, "trim")
            plan.set(wx, wz, top + 5 + up, "fang_up")
    tip = top + 2 + spire
    for dh, name in ((0, "gilt"), (1, "gilt"), (3, "gilt")):
        plan.set(x, z, tip + dh, name)


def watcher_figure(plan, x, z, h, out):
    """A small hooded watcher looking ``out`` (a unit step): a broad robe narrowing to a cowl with one burning eye."""
    ox, oz = out
    sx, sz = (1, 0) if oz else (0, 1)
    for dh, half in enumerate((1, 1, 1, 1, 0, 1, 0)):
        for side in range(-half, half + 1):
            plan.set(x + side * sx, z + side * sz, h + dh, "sentinel_stone")
    for side in (-1, 1):
        plan.set(x + side * sx, z + side * sz, h + 4, "sentinel_stone")
    for side in (-1, 1):
        plan.set(x + side * sx + ox, z + side * sz + oz, h + 4, "sentinel_stone")
    plan.set(x + ox, z + oz, h + 5, "sentinel_stone")
    plan.set(x + ox, z + oz, h + 4, "light")
    plan.set(x, z, h + 7, "fang_up")


def dress_curtain(plan, a, b, outward, ground):
    """Courses, machicolations, niches, gargoyles and banners along one stretch of the curtain wall."""
    (ax, az), (bx, bz) = a, b
    length = math.hypot(bx - ax, bz - az)
    ux, uz = (bx - ax) / length, (bz - az) / length
    nx, nz = outward
    for k in range(int(length) + 1):
        x, z = ax + ux * k, az + uz * k
        base = int(ground(z))
        top = base + 28
        out = lambda off: (x + nx * off, z + nz * off)
        plan.set(*out(3), base + 5, "trim")
        if k % 2 == 0:  # machicolations
            plan.set(*out(3), top - 1, "trim")
            plan.set(*out(3), top - 2, "trim")
        if k % 4 == 0:
            plan.set(*out(3), top + 4, "trim")
        if k % 13 == 0:  # pinnacles on the buttresses
            for off, drop in ((3, 6), (4, 12), (5, 18)):
                plan.set(*out(off), top - drop + 1, "trim")
                plan.set(*out(off), top - drop + 2, "fang_up")
        if k % 13 in (5, 6, 7):  # pale jambs and a hood round the lancet
            if k % 13 != 6:
                for h in range(top - 13, top - 8):
                    plan.set(*out(3), h, "trim")
            plan.set(*out(3), top - 8, "trim")
        if k % 13 == 10 and k + 2 < length:  # a niche with a watcher in it
            for j in (-1, 0, 1):
                for h in range(base + 8, base + 15 - abs(j)):
                    plan.set(x + ux * j + nx * 2, z + uz * j + nz * 2, h, "damp")
                plan.set(x + ux * j + nx * 3, z + uz * j + nz * 3, base + 7, "trim")
            watcher_figure(plan, round(x + nx * 3), round(z + nz * 3), base + 8,
                           (0, -1) if abs(nz) > abs(nx) else (1 if nx > 0 else -1, 0))
        if k % 26 == 19:  # a gargoyle, spitting Ichor
            for off in (3, 4, 5):
                plan.set(*out(off), top - 5, "trim")
            plan.set(*out(5), top - 4, "skull")
            for h in range(top - 22, top - 5):
                plan.set(*out(5), h, "ichorfall")
        if k % 18 == 9:  # fire baskets that throw their light up the wall
            plan.set(*out(4), base + 5, "trim")
            plan.set(*out(4), base + 6, "brazier")
            plan.light(*out(8), base + 9, plan.d.EMBER, 21)
    if nz < -0.6:
        for k in range(8, int(length) - 6, 26):
            plan.banner(ax + ux * k + nx * 4, az + uz * k + nz * 4, ground(az + uz * k) + 24, 14, 3)


def gate_maw(plan):
    """The gate as a mouth: fangs round the arch, a row of skulls, and over them an enormous carved eye."""
    d = plan.d
    face = 382
    for x in range(-9, 10):  # a pale jawbone round the arch
        top = 61 + 22 - max(0, abs(x) - 1)
        if abs(x) <= 7:
            for h in (top + 1, top + 2):
                plan.set(x, face, h, "bone")
        else:
            plan.fill(x, face, 61, x, face, 78, "bone")
    for x in range(-6, 7):  # fangs hanging from the arch and rising from the sill
        top = 61 + 22 - max(0, abs(x) - 1)
        if x % 2 == 0:
            long = 2 + (3 if abs(x) in (4,) else 1 if abs(x) in (0, 2) else 0)
            for k in range(long - 1):
                plan.set(x, face, top - k, "bone")
            plan.set(x, face, top - long + 1, "fang_down")
        if abs(x) in (4, 6):
            plan.set(x, face, 62, "bone")
            plan.set(x, face, 63, "fang_up")
    for x in range(-8, 9, 2):
        plan.set(x, face - 1, 86, "skull")
        plan.set(x, face, 85, "trim")
        plan.set(x, face - 1, 85, "trim")
    centre = 95
    for x in range(-13, 14):  # the eye
        lid = 7.2 * max(0, 1 - (x / 13.0) ** 2) ** 0.75
        for h in range(centre - 9, centre + 10):
            dh = h - centre
            if abs(dh) <= lid - 1.2:
                pupil = abs(x) <= 1.6 * max(0, 1 - (dh / 6.0) ** 2) + 0.1
                far = math.hypot(x / 1.5, dh) + 1.3 * math.sin(math.atan2(dh, x) * 17) + ((x * 7 + dh * 13) % 5) * 0.22
                plan.set(x, face, h, "void" if pupil else "iris_hot" if far < 2.6 else "iris_mid" if far < 5.2
                         else "iris_edge")
            elif abs(dh) <= lid + 0.8:
                plan.set(x, face, h, "gilt")
                plan.set(x, face - 1, h, "gilt") if dh > 0 else None
            elif lid and lid + 0.8 < dh <= lid + 2.4:
                plan.set(x, face, h, "trim")
    for x in (-10, -5, 0, 5, 10):  # spines over the brow
        base = centre + int(7.2 * (1 - (x / 13.0) ** 2) ** 0.75) + 3
        for k in range(4 if x == 0 else 2):
            plan.set(x, face, base + k, "trim")
        plan.set(x, face, base + (4 if x == 0 else 2), "fang_up")
    plan.light(0, face - 7, centre, d.RED_LIGHT, 22)
    for side in (-1, 1):
        plan.light(side * 15, 374, 68, d.EMBER, 20)
        for h in range(66, 80):
            half = 3 if h < 76 else 79 - h
            plan.fill(side * 15 - half, 380, h, side * 15 + half, 380, h, "void")
            for edge in (-1, 1):
                plan.set(side * 15 + edge * (half + 1), 379, h, "trim")
        plan.fill(side * 15 - 4, 378, 65, side * 15 + 4, 380, 65, "trim")
        watcher_figure(plan, side * 15, 379, 66, (0, -1))
        plan.banner(side * 15 - 2, 378, 106, 20, 5)


def rose(plan, x, z, h, r, toward):
    """A rose window shaped round an eye, on a gable facing ``toward`` (-1 south, 1 north)."""
    for dx in range(-r - 2, r + 3):
        for dh in range(-r - 2, r + 3):
            dist = math.hypot(dx, dh)
            if dist <= r:
                angle = math.degrees(math.atan2(dh, dx)) % 30
                pupil = abs(dx) <= 1.4 * max(0, 1 - (dh / (r * 0.6)) ** 2)
                name = "void" if pupil else "trim" if (min(angle, 30 - angle) < 4 and dist > r * 0.45) or abs(
                    dist - r * 0.55) < 0.55 else "light" if dist < r * 0.45 else "window"
                plan.set(x + dx, z, h + dh, name)
                plan.set(x + dx, z - toward, h + dh, "void")
            elif dist <= r + 1.4:
                plan.set(x + dx, z, h + dh, "trim")
                plan.set(x + dx, z + toward, h + dh, "trim")
    plan.light(x, z + toward * 5, h, plan.d.RED_LIGHT, r * 2.6)


def dress_hall(plan, x0, z0, x1, z1, floor, wall, roof):
    tall = int((wall - floor) * 0.56)
    sill = wall - tall - 5
    for x in range(x0 + 4, x1 - 4, 8):  # pale jambs, sills and pointed hoods round the lancets
        for z, out in ((z0, -1), (z1, 1)):
            for dx in (-1, 3):
                plan.fill(x + dx, z + out, sill - 1, x + dx, z + out, sill + tall - 2, "trim")
            for dx, dh in ((0, 0), (1, 1), (2, 0)):
                plan.set(x + dx, z + out, sill + tall + dh, "trim")
            plan.fill(x, z + out, sill - 1, x + 2, z + out, sill - 1, "trim")
            bz = z + out * 3
            plan.fill(x + 5, bz, wall - 4, x + 6, bz, wall - 3, "trim")
            plan.set(x + 5, bz, wall - 2, "fang_up")
    for x in (x0, x1):
        out = -1 if x == x0 else 1
        for z in range(z0 + 4, z1 - 4, 8):
            for dz in (-1, 3):
                plan.fill(x + out, z + dz, sill - 1, x + out, z + dz, sill + tall - 2, "trim")
            for dz, dh in ((0, 0), (1, 1), (2, 0)):
                plan.set(x + out, z + dz, sill + tall + dh, "trim")
    for h in (floor + 3, wall):
        plan.fill(x0, z0 - 1, h, x1, z0 - 1, h, "trim")
        plan.fill(x0, z1 + 1, h, x1, z1 + 1, h, "trim")
    across_x = (x1 - x0) < (z1 - z0)
    if across_x:  # the ridge crest, and a rose in the gable that faces down the island
        mid = (x0 + x1) // 2
        for z in range(z0, z1 + 1, 3):
            plan.set(mid, z, roof + 1, "trim")
            plan.set(mid, z, roof + 2, "fang_up")
        r = min(8, (x1 - x0) // 2 - 6)
        if r >= 3:
            rose(plan, mid, z0 - 1, wall + int((roof - wall) * 0.3), r, -1)
    else:
        mid = (z0 + z1) // 2
        for x in range(x0, x1 + 1, 3):
            plan.set(x, mid, roof + 1, "trim")
            plan.set(x, mid, roof + 2, "fang_up")
        half = (z1 - z0) / 2 + 1
        for x in range(x0 + 6, x1 - 5, 10):  # a row of dormers on the slope that faces south
            k = int(half * 0.3)
            z, h = z0 - 1 + k, int(wall + 1 + (roof - wall) * k / (half + 1))
            plan.fill(x - 2, z - 2, h, x + 2, z + 1, h + 3, "redbrick")
            for dx in (-1, 0, 1):
                plan.fill(x + dx, z - 2, h + 1, x + dx, z - 2, h + 2, "window")
            plan.set(x, z - 2, h + 3, "window_top")
            for step in range(3):
                plan.fill(x - 3 + step, z - 3, h + 4 + step, x + 3 - step, z + 1, h + 4 + step, "redslate")
                plan.set(x - 3 + step, z - 3, h + 4 + step, "trim")
                plan.set(x + 3 - step, z - 3, h + 4 + step, "trim")
            plan.set(x, z - 3, h + 7, "fang_up")


def dress_tier(plan, tx, tz, h0, h1, r):
    """One storey of the Great Tower: a colonnade under the setback, gables over the lancets, watchers on it."""
    ring(plan, tx, tz, r, h0 + 2, "trim", reach=1.4)
    ring(plan, tx, tz, r, h1 - 9, "trim", reach=1.4)
    for k in range(48):  # an open gallery: pale shafts before a smouldering recess
        a = math.radians(k * 7.5)
        px, pz = tx + math.cos(a) * (r + 1.4), tz + math.sin(a) * (r + 1.4)
        if k % 2 == 0:
            plan.fill(px, pz, h1 - 8, px, pz, h1 - 3, "trim")
        else:
            plan.fill(tx + math.cos(a) * r, tz + math.sin(a) * r, h1 - 8, tx + math.cos(a) * r,
                      tz + math.sin(a) * r, h1 - 4, "damp")
    for k in range(1, 24, 2):  # steep gables over the lancet columns
        a = math.radians(k * 15 + 7.5)
        sx, sz = -math.sin(a), math.cos(a)
        for sill in range(h0 + 5, h1 - 16, 11):
            for side, dh in ((-1.6, 4), (-0.8, 5), (0, 6), (0.8, 5), (1.6, 4)):
                plan.set(tx + math.cos(a) * (r + 0.8) + sx * side, tz + math.sin(a) * (r + 0.8) + sz * side,
                         sill + dh, "trim")
    for k in range(8):
        a = math.radians(k * 45)
        ux, uz = math.cos(a), math.sin(a)
        out = (0, -1 if uz < 0 else 1) if abs(uz) >= abs(ux) else (1 if ux > 0 else -1, 0)
        watcher_figure(plan, round(tx + ux * (r + 2.2)), round(tz + uz * (r + 2.2)), h1 + 1, out)
