"""The Black Keep at full size, and the land between it and the Ash Gate, for the Rift's concept pictures.

Plan coordinates are those of scripts/draw_rift_concept.py (the approved map and side view): x east, z north from the
arrival, heights above the Ichor. The throne is 180 up and the horns round it reach 250; the Keep is 224 wide.
This is the model the island's builder (phase 4-5) should follow. ``d`` is the draw_rift_blocks module.
"""
import math

import numpy as np

import rift_keep_detail as detail

CRAG = [(-24, 378), (24, 378), (78, 394), (112, 436), (108, 496), (82, 540), (62, 584), (0, 600), (-62, 584),
        (-82, 540), (-108, 492), (-112, 434), (-76, 394)]
WARD = [(-24, 213), (20, 214), (44, 232), (82, 246), (84, 272), (62, 286), (76, 314), (48, 340), (20, 352),
        (-26, 352), (-72, 332), (-80, 308), (-62, 290), (-70, 270), (-86, 244), (-80, 222), (-52, 216)]
WALL = [(18, 388), (70, 402), (98, 440), (94, 492), (70, 534), (50, 576), (0, 590), (-50, 576), (-70, 534),
        (-92, 490), (-96, 438), (-68, 402), (-18, 388)]
# the curtain's towers: x, z, top of the walls above the Ichor, spire
TURRETS = [(70, 402, 110, 24), (98, 440, 134, 28), (94, 492, 160, 30), (70, 534, 176, 32), (50, 576, 178, 34),
           (0, 590, 190, 36), (-50, 576, 172, 34), (-70, 534, 182, 34), (-92, 490, 158, 30), (-96, 438, 132, 28),
           (-68, 402, 110, 24)]
SLENDER = [(-22, 474, 164, 34, 5), (30, 478, 170, 30, 5), (-40, 504, 200, 32, 6), (36, 582, 204, 32, 5),
           (-30, 586, 188, 30, 5)]
TOWER = (0, 540)  # the Great Tower
TIERS = [(94, 117, 39), (118, 141, 32), (142, 163, 27), (164, 171, 23)]
STACKS = [(14, 124, 13), (40, 139, 15), (30, 159, 14), (-5, 171, 17), (-23, 189, 13), (-6, 206, 14),
          (84, 143, 10), (67, 195, 9), (-65, 150, 11), (-71, 183, 9)]


def ground(z):
    """The crag's top: the outer bailey, a climb, then the inner ward."""
    return 62 if z < 446 else min(94, 62 + (z - 446) * 32 / 24)


def _inside(poly, xs, zs):
    """Signed distance to a polygon (positive inside) at arrays of points."""
    inside = np.zeros(xs.shape, bool)
    dist = np.full(xs.shape, 1e9)
    for (ax, az), (bx, bz) in zip(poly, poly[1:] + poly[:1]):
        cross = (az > zs) != (bz > zs)
        inside ^= cross & (xs < (bx - ax) * (zs - az) / (bz - az + 1e-9) + ax)
        t = np.clip(((xs - ax) * (bx - ax) + (zs - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2), 0, 1)
        dist = np.minimum(dist, np.hypot(xs - ax - (bx - ax) * t, zs - az - (bz - az) * t))
    return np.where(inside, dist, -dist)


class Plan:
    def __init__(self, d, w, ox, oz, rng):
        self.d, self.w, self.ox, self.oz, self.rng = d, w, ox, oz, rng
        self.sea = d.SEA

    def at(self, x, z, h):
        return int(round(self.ox + x)), int(round(self.sea + h)), int(round(self.oz + z))

    def fill(self, x0, z0, h0, x1, z1, h1, name):
        self.w.fill(self.at(x0, z0, h0), self.at(x1, z1, h1), name)

    def set(self, x, z, h, name):
        self.w.set(*self.at(x, z, h), name)

    def light(self, x, z, h, colour, radius):
        self.w.light(self.at(x, z, h), colour, radius)

    def tower(self, x, z, r, h0, h1, spire, windows=True):
        self.plain_tower(x, z, r, h0, h1, spire, windows)
        if spire:
            detail.dress_tower(self, x, z, r, h0, h1, spire)

    def plain_tower(self, x, z, r, h0, h1, spire, windows=True):
        ix, y0, iz = self.at(x, z, h0)
        self.d.tower(self.w, ix, iz, r, y0, self.sea + int(h1), self.rng, spire, windows)

    def banner(self, x, z, h, length, wide, face="s"):
        bx, y, bz = self.at(x, z, h)
        self.d.banner(self.w, bx, y, bz, length, face, wide)

    def masonry(self, x0, z0, h0, x1, z1, h1):
        self.fill(x0, z0, h0, x1, z1, h1, "riftbrick")

    def land(self, poly, top, cliff_noise, surface="ashstone"):
        """Fills a polygon from under the Ichor up to ``top(z)``, with a ragged, battered cliff."""
        xs = np.arange(min(p[0] for p in poly) - 14, max(p[0] for p in poly) + 15)
        zs = np.arange(min(p[1] for p in poly) - 14, max(p[1] for p in poly) + 15)
        gx, gz = np.meshgrid(xs, zs, indexing="ij")
        edge = _inside(poly, gx.astype(float), gz.astype(float))
        for i, x in enumerate(xs):
            for j, z in enumerate(zs):
                e = edge[i, j] + (cliff_noise(x / 6.0, z / 6.0) - 0.5) * 12
                if e <= -6:
                    continue
                high = top(z)
                h = high if e >= 0 else high * max(0, 1 + e / 6) * 0.7
                self.fill(x, z, -self.sea, x, z, h, surface)

    def hall(self, x0, z0, x1, z1, floor, wall, roof):
        """A hall with buttresses, tall lancets of blood glass and a steep slate roof along its long side."""
        self.fill(x0, z0, floor, x1, z1, wall, "redbrick")
        self.fill(x0 + 2, z0 + 2, floor + 1, x1 - 2, z1 - 2, wall - 1, None)
        tall = int((wall - floor) * 0.56)
        sill = wall - tall - 5
        for z in (z0, z1):
            for x in range(x0 + 4, x1 - 4, 8):
                for h in range(sill, sill + tall):
                    for dx in (0, 1, 2):
                        self.set(x + dx, z, h, "window_top" if h == sill + tall - 1 else "window")
                self.masonry(x + 5, z - 2 if z == z0 else z + 1, floor, x + 6, z - 1 if z == z0 else z + 2, wall - 5)
        for x in (x0, x1):
            for z in range(z0 + 4, z1 - 4, 8):
                for h in range(sill, sill + tall):
                    for dz in (0, 1, 2):
                        self.set(x, z + dz, h, "window_top" if h == sill + tall - 1 else "window")
        self.fill(x0, z0, wall, x1, z1, wall, "arcade")
        across_x = (x1 - x0) < (z1 - z0)
        half = ((x1 - x0) if across_x else (z1 - z0)) / 2 + 1
        rise = roof - wall
        for k in range(int(half) + 1):
            h0, h1 = wall + 1 + rise * k / (half + 1), wall + 1 + rise * (k + 1) / (half + 1)
            if across_x:
                for x in (x0 - 1 + k, x1 + 1 - k):
                    self.fill(x, z0, h0, x, z1, h1, "shingles")
                    for z in (z0, z1):  # the gable ends
                        self.masonry(x, z, wall, x, z, h0 - 1)
            else:
                for z in (z0 - 1 + k, z1 + 1 - k):
                    self.fill(x0, z, h0, x1, z, h1, "shingles")
                    for x in (x0, x1):
                        self.masonry(x, z, wall, x, z, h0 - 1)
        detail.dress_hall(self, x0, z0, x1, z1, floor, wall, roof)
        for x, z in ((x0, z0), (x1, z0), (x0, z1), (x1, z1)):
            self.tower(x, z, 3, floor, wall + 8, 18, False)

    def curtain(self):
        for (ax, az), (bx, bz) in zip(WALL, WALL[1:]):
            length = math.hypot(bx - ax, bz - az)
            ux, uz = (bx - ax) / length, (bz - az) / length
            nx, nz = uz, -ux
            if (ax + bx) / 2 * nx + ((az + bz) / 2 - 490) * nz < 0:
                nx, nz = -nx, -nz  # outwards
            for k in range(int(length) + 1):
                x, z = ax + ux * k, az + uz * k
                base = ground(z)
                top = base + 28
                for off in range(-2, 3):
                    self.masonry(x + nx * off, z + nz * off, base - 14, x + nx * off, z + nz * off, top)
                self.set(x + nx * 3, z + nz * 3, top, "arcade")
                self.set(x + nx * 3, z + nz * 3, top - 4, "slab_top")
                if k % 4 < 2:
                    self.fill(x + nx * 3, z + nz * 3, top + 1, x + nx * 3, z + nz * 3, top + 3, "riftbrick")
                if k % 13 == 6:
                    for h, glass in zip((top - 12, top - 11, top - 10, top - 9), ("window",) * 3 + ("window_top",)):
                        self.set(x + nx * 2, z + nz * 2, h, glass)
                if k % 13 == 0:  # buttresses
                    for off, drop in ((3, 6), (4, 12), (5, 18)):
                        self.masonry(x + nx * off, z + nz * off, base - 14, x + nx * off + ux, z + nz * off + uz,
                                     top - drop)
            detail.dress_curtain(self, (ax, az), (bx, bz), (nx, nz), ground)

    def great_tower(self):
        tx, tz = TOWER
        w, d = self.w, self.d
        for h0, h1, r in TIERS:
            for x in range(-r - 1, r + 2):
                for z in range(-r - 1, r + 2):
                    dist = math.hypot(x, z)
                    if r - 2.2 < dist <= r + 0.4:
                        self.masonry(tx + x, tz + z, h0, tx + x, tz + z, h1)
                    elif dist <= r:
                        self.set(tx + x, tz + z, h1, "tiles")
                    if r + 0.4 < dist <= r + 1.5:
                        self.set(tx + x, tz + z, h1, "arcade")
                        self.set(tx + x, tz + z, h1 - 1, "slab_top")
                        if (x + z) % 3:
                            self.set(tx + x, tz + z, h1 + 1, "riftbrick")
            for k in range(8):
                a = math.radians(k * 45)
                px, pz = tx + math.cos(a) * (r + 3), tz + math.sin(a) * (r + 3)
                self.light(px, pz, h1 + 4, d.EMBER if k % 2 else d.RED_LIGHT, 19)
                self.set(tx + math.cos(a) * (r + 1), tz + math.sin(a) * (r + 1), h1 + 2, "brazier")
            for k in range(24):  # ribs, and lancets between them
                a = math.radians(k * 15 + 7.5)
                px, pz = tx + math.cos(a) * (r + 1), tz + math.sin(a) * (r + 1)
                if k % 2 == 0:
                    self.fill(px, pz, h0, px, pz, h1 - 2, "pillar")
                else:
                    gx, gz = tx + math.cos(a) * r, tz + math.sin(a) * r
                    for sill in range(h0 + 5, h1 - 6, 11):
                        for dh in range(5):
                            self.set(gx, gz, sill + dh, "window_top" if dh == 4 else "window")
            detail.dress_tier(self, tx, tz, h0, h1, r)
            for k in range(8):  # pinnacles round each setback
                a = math.radians(k * 45 + 22.5)
                self.tower(tx + math.cos(a) * (r + 1), tz + math.sin(a) * (r + 1), 2, h1 - 6, h1 + 6, 14, False)
        for k in range(8):  # flying buttresses from the rock to the second setback
            a = math.radians(k * 45)
            ux, uz = math.cos(a), math.sin(a)
            px, pz = tx + ux * 50, tz + uz * 50
            if abs(px - 66) < 18 and abs(pz - 506) < 22:
                continue
            self.tower(px, pz, 3, 60, 122, 18, False)
            for lift in (0, 18):
                curve = []
                for s in range(21):
                    t = s / 20
                    curve.append(self.at(tx + ux * (49 - 18 * t), tz + uz * (49 - 18 * t),
                                         98 + lift + 24 * math.sin(t * math.pi / 2)))
                d.sweep(w, curve, "riftbrick", 2)
        for k in range(24):  # a burning band of glass under the arena
            a = math.radians(k * 15)
            for dh in range(3):
                self.set(tx + math.cos(a) * 26, tz + math.sin(a) * 26, 173 + dh, "window_top" if dh == 2 else "window")
        for k in range(48):
            a = math.radians(k * 7.5)
            if k % 3:
                self.set(tx + math.cos(a) * 36, tz + math.sin(a) * 36, 180, "light")
        # the great window of the Eye, on the face that looks down the island
        face = tz - TIERS[0][2] - 1
        for h in range(98, 137):
            half = 8 if h < 122 else max(0, 8 - (h - 122) * 0.62)
            for x in range(-9, 10):
                if abs(x) <= half:
                    lead = abs(x) in (0, 4) or (h - 98) % 8 == 7
                    self.fill(x, face, h, x, face + 2, h, "iron" if lead else "window")
                elif abs(x) <= half + 1.6:
                    self.fill(x, face - 1, h, x, face + 2, h, "arcade")
        self.light(0, face - 8, 116, d.RED_LIGHT, 40)
        for side in (-1, 1):
            self.banner(tx + side * 19 - 2, tz - 36, 117, 20, 4)
            self.banner(tx + side * 12 - 1, tz - 31, 140, 17, 3)
        # the arena on top: corbelled out, ringed, and crowned with horns
        for h in range(172, 180):
            r = 23 + (h - 171) * 1.6
            for x in range(-37, 38):
                for z in range(-37, 38):
                    dist = math.hypot(x, z)
                    if dist <= r and (dist > r - 3 or h == 179):
                        self.set(tx + x, tz + z, h, "chiseled" if h == 175 else "riftbrick")
        for x in range(-37, 38):
            for z in range(-37, 38):
                dist = math.hypot(x, z)
                if dist <= 36:
                    self.set(tx + x, tz + z, 180, "tiles")
                if 34.5 < dist <= 36:
                    self.set(tx + x, tz + z, 181, "arcade")
        for k, tip in enumerate((250, 228, 250, 228, 250, 228, 250, 228)):
            a = math.radians(k * 45 + 22.5)
            curve = []
            for s in range(41):
                t = s / 40
                r = 35 + 7 * math.sin(t * math.pi * 0.8) - 12 * t ** 2
                curve.append(self.at(tx + math.cos(a) * r, tz + math.sin(a) * r, 176 + (tip - 176) * t))
            d.sweep(w, curve[:18], "ashstone", 3)
            d.sweep(w, curve[17:31], "ashstone", 2)
            d.sweep(w, curve[30:], "ashstone")
            self.light(tx + math.cos(a) * 31, tz + math.sin(a) * 31, 186, d.EMBER, 22)

    def build(self):
        d, w = self.d, self.w
        cliff = d.noise2(41)
        self.land(CRAG, ground, cliff)
        self.curtain()
        # the gatehouse
        for side in (-1, 1):
            self.tower(side * 15, 389, 9, 30, 112, 26)
            self.tower(side * 24, 398, 4, 56, 120, 22)
        self.masonry(-8, 386, 62, 8, 398, 100)
        gx, gy, gz = self.at(0, 384, 61)
        d.arch_gate(w, gx, gy, gz, 6, 22, self.rng, 16)
        self.fill(-8, 383, 101, 8, 383, 101, "arcade")
        for x in range(-8, 9, 3):
            self.fill(x, 383, 102, x, 383, 104, "riftbrick")
        self.light(0, 402, 72, d.RED_LIGHT, 30)
        detail.gate_maw(self)
        for x, z, top, spire in TURRETS:
            self.tower(x, z, 7, 40, top, spire)
            for k in range(8):  # lancets all round, just under each crown
                a = math.radians(k * 45)
                for dh in range(6):
                    self.set(x + math.cos(a) * 7, z + math.sin(a) * 7, top - 12 + dh,
                             "window_top" if dh == 5 else "window")
            self.light(x, z - 11, top + 1, d.RED_LIGHT, 22)
            for k in range(4):  # a watch fire on each face of the crown
                a = math.radians(k * 90 + 270)
                self.fill(x + math.cos(a) * 8, z + math.sin(a) * 8, top + 3,
                          x + math.cos(a) * 8 + 1, z + math.sin(a) * 8, top + 4, "light")
        # the halls round the courts
        self.hall(-70, 414, -24, 462, 62, 108, 138)  # the Great Hall
        self.hall(-91, 432, -73, 454, 62, 94, 110)  # the treasury
        self.hall(18, 406, 62, 432, 62, 90, 108)
        self.hall(54, 442, 86, 458, 62, 94, 112)
        self.hall(-80, 478, -52, 520, 94, 126, 150)  # the Chapel of the Eye
        for x, z, top, spire, r in SLENDER:
            self.tower(x, z, r, 60, top, spire)
        # the East Tower and the High Bridge
        self.tower(66, 506, 14, 60, 194, 40)
        for h in (118, 156):
            for k in range(8):
                a = math.radians(k * 45)
                self.tower(66 + math.cos(a) * 14, 506 + math.sin(a) * 14, 2, h, h + 16, 14, False)
        self.banner(62, 490, 168, 28, 8)
        for k in range(29):
            t = k / 28
            x, z = 56 - 30 * t, 512 + 12 * t
            under = 124 - int(round((1 - math.sqrt(max(0, 1 - (t * 2 - 1) ** 2))) * 16))
            self.masonry(x, z - 2, under, x, z + 2, 127)
            for edge in (-3, 3):
                self.set(x, z + edge, 128, "wall_x")
        self.great_tower()
        # braziers along the foot of the wall, to light it from below
        for x in (-58, -38, 38, 58):
            self.masonry(x - 2, 380, 40, x + 2, 384, 61)
            self.set(x, 382, 62, "brazier")
            self.light(x, 379, 68, d.EMBER, 46)
        for x, z, h in ((-50, 412, 100), (40, 404, 96), (-70, 470, 130), (60, 484, 140), (0, 486, 120), (-30, 520, 170),
                        (30, 520, 176), (0, 498, 160), (-96, 420, 96), (96, 424, 96), (0, 470, 96)):
            self.light(x, z, h, d.RED_LIGHT, 52)
        # the causeway over the gulf, on two great arches
        for z in range(346, 386):
            h = 42 + int((z - 346) * 20 / 40)
            t = ((z - 346) % 20) / 20 * 2 - 1
            under = -self.sea if (z - 346) % 20 in (0, 19) else h - 4 - int(round((1 - math.sqrt(max(0, 1 - t * t))) * 22))
            self.masonry(-7, z, under, 7, z, h)
            self.fill(-6, z, h, 6, z, h, "tiles")
            for x in (-7, 7):
                self.set(x, z, h + 1, "wall_z")
                if z % 10 == 5:
                    self.fill(x, z, h + 1, x, z, h + 3, "pillar")
                    self.set(x, z, h + 4, "lantern")
                    self.light(x, z, h + 4, d.WARM, 12)
        w.grid[w.grid == w.ids["shingles"]] = w.ids["redslate"]
        self.ichorfalls()
        # the chains that hold the Keep to the sky
        for a, b in (((66, 506, 188), (170, 560, 262)), ((-70, 534, 176), (-168, 590, 262)),
                     ((98, 440, 130), (146, 420, -6)), ((-96, 438, 128), (-146, 416, -6)),
                     ((30, 478, 166), (66, 506, 192)), ((-40, 504, 196), (-20, 534, 176))):
            long = math.dist(a, b)
            self.d.chain_line(w, self.at(*a), self.at(*b), long * 0.04, 7.5 if long > 80 else 3.6)

    def ichorfalls(self):
        """Ichor pouring out from under the walls, down the cliffs and into the sea."""
        d, w = self.d, self.w
        for x, wide in ((-52, 3), (-30, 2), (24, 2), (46, 4), (70, 2), (-74, 3)):
            lip = None
            for h in range(58, -1, -1):
                column = None
                for k in range(wide):
                    ix, iy, _ = self.at(x + k, 0, h)
                    south = np.nonzero(w.grid[ix, iy, self.at(0, 366, 0)[2]:self.at(0, 440, 0)[2]])[0]
                    if len(south):
                        z = self.at(0, 366, 0)[2] + int(south.min()) - 1
                        column = z if column is None else min(column, z)
                if column is None:
                    continue
                lip = column if lip is None else min(lip, column)
                for k in range(wide):
                    ix, iy, _ = self.at(x + k, 0, h)
                    w.fill((ix, iy, lip), (ix, iy, lip + 1), "channel")
                if h % 11 == 5:
                    lx, ly, _ = self.at(x + wide / 2, 0, h)
                    w.light((lx, ly, lip - 2), d.RED_LIGHT, 13)

    def midland(self, from_z, bell=True):
        """The land between: the bridges' stacks and the Outer Ward's terraces and ruins, roughly massed, for the
        views that look across them to the Keep."""
        d, rng = self.d, self.rng
        n = d.noise2(43)
        for x, z, h in STACKS:
            if z < from_z:
                continue
            poly = [(x + math.cos(k / 10 * math.tau) * 9, z + math.sin(k / 10 * math.tau) * 9) for k in range(10)]
            self.land([(round(a), round(b)) for a, b in poly], lambda _z, h=h: h + 6, n)
        route = [(14, 112, 14), (14, 124, 18), (40, 139, 18), (30, 159, 20), (-5, 171, 20), (-23, 189, 22),
                 (-6, 208, 24), (-4, 214, 25)]
        for (ax, az, ah), (bx, bz, bh) in zip(route, route[1:]):
            steps = int(math.hypot(bx - ax, bz - az))
            for s in range(steps + 1):
                t = s / max(1, steps)
                x, z, h = ax + (bx - ax) * t, az + (bz - az) * t, ah + (bh - ah) * t
                if z >= from_z:
                    self.masonry(x - 3, z, h - 3, x + 3, z, h)
        if from_z < 346:
            low = [(a, max(b, int(from_z))) for a, b in WARD]
            if from_z < 345:
                self.land(low, lambda z: 25 if z < 252 else 33 if z < 289 else 40, n)
            for _ in range(230):
                x, z = rng.randrange(-76, 70), rng.randrange(222, 340)
                if z < from_z or abs(x) < 8:
                    continue
                base = 25 if z < 252 else 33 if z < 289 else 40
                wx, wz, tall = rng.randrange(5, 12), rng.randrange(4, 10), rng.randrange(5, 17)
                self.masonry(x, z, base, x + wx, z + wz, base + tall)
                self.fill(x + 1, z + 1, base + 1, x + wx - 1, z + wz - 1, base + tall + 1, None)
                for _gap in range(3):
                    gx, gz = x + rng.randrange(wx), z + rng.randrange(wz)
                    self.fill(gx, gz, base + rng.randrange(3, tall), gx + 3, gz + 2, base + tall + 1, None)
                if rng.random() < 0.25:
                    self.set(x + wx // 2, z, base + 4, "window")
            if from_z < 322 and bell:
                self.tower(-22, 322, 5, 40, 80, 14)


def stage(d, scene, ox, oz, rng, cam, target, from_z, extra=None):
    """Puts a zone's scene into a world that also holds the Keep at its true distance and size. ``ox``, ``oz`` are
    where the plan's (0, 0) falls in the scene; ``from_z`` the plan z from which the scene itself no longer covers the
    land. Returns the world and the camera moved with it."""
    shift = 175 - ox
    size = (350, d.SEA + 274, max(scene.grid.shape[2], oz + 614))
    w = d.make_world(size)
    plan = Plan(d, w, ox + shift, oz, rng)
    plan.build()
    plan.midland(from_z)
    d.weather(w, foot=d.SEA + 62, waterline=d.SEA, bands=0, seed=9, high_soot=0.03)
    if extra:
        extra(plan)
    sx, sy, sz = scene.grid.shape
    own = scene.grid > 0
    w.grid[shift:shift + sx, :sy, :sz][own] = scene.grid[own]
    move = lambda p: (p[0] + shift, p[1], p[2])
    for pos, colour, radius in scene.lights:
        w.lights.append((pos + np.array((shift, 0, 0), np.float32), colour, radius))
    w.embers += [(move(p), c, s) for p, c, s in scene.embers]
    w.chains += [(move(a), move(b), sag, link) for a, b, sag, link in scene.chains]
    return w, move(cam), move(target)
