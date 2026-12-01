"""The Rift's island (docs/corrupt-dimension-plan.md phase 4), block by block, as the game builds it.

Composed in the approved map's coordinates (scripts/draw_rift_concept.py: x east, z north from the arrival, heights
above the Ichor) with the builders that drew the approved pictures (draw_rift_blocks.py, rift_keep.py), and written to
data/mechanical/rift/island.bin for rift/RiftIsland.java. Fails if the way cannot be walked from the arrival to every
gate and quest place. Run: python scripts/gen_rift_island.py [--map picture.png]
"""
import collections
import gzip
import json
import math
import random
import struct
import sys
from collections import deque
from pathlib import Path

import numpy as np

import draw_rift_blocks as c
import gen_rift_blocks as blocks
import rift_keep
import rift_keep_inside
from draw_rift_concept import PATH, SHORTCUTS, SPURS, STACKS

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/data/mechanical/rift/island.bin"
ASSETS = ROOT / "src/main/resources/assets/mechanical"
# the painted Keep: this many blocks square, its middle this high over the Ichor (client/RiftSky's KEEP_ numbers)
CARD_BLOCKS, CARD_MIDDLE, CARD_PIXELS = 300, 125, 768
M = "mechanical:"
GAME_SEA = 32  # Rift.SEA
OX, OZ = 150, 24  # where the map's (0, 0) lies in the grid
SIZE = (300, c.SEA + 276, 650)
SHORE = [(-14, -6), (30, 0), (52, 22), (48, 48), (78, 64), (76, 86), (48, 96), (30, 112), (0, 116), (-22, 104),
         (-52, 110), (-66, 92), (-48, 76), (-82, 74), (-80, 56), (-56, 40), (-48, 16)]
GATE_A, GATE_B = (14, 112, 14), (-5, 212, 24)
ARRIVAL = (0, 14, 5)
# the gates the quests open: where each bars the way (x, z, floor), half its width, its height, and the axis it spans
BARS = {"A": ((14, 112, 14), 7, 12, "x"), "B": ((-5, 213, 24), 7, 12, "x"), "C": ((0, 385, 61), 8, 24, "x"),
        "D": ((16, 540, 176), 6, 12, "z")}
# what lies behind each gate and must not be reached while it is shut
BEHIND = {"A": "Chain Gate", "B": "Keep Gate", "C": "Great Hall", "D": "Throne of the Eye"}
# the monsters' posts: kind, then places on the map (they are moved to the nearest spot one can walk to)
POSTS = {
    "ash_husk": [(-30, 54), (-60, 52), (-68, 70), (-62, 62), (-20, 90), (-48, 96), (-34, 92), (48, 74), (64, 78),
                 (58, 68), (-8, 72), (18, 84), (-40, 40), (10, 98), (28, 60), (-14, 104)],
    "ashen_wretch": [(-50, 60), (-26, 76), (40, 66), (6, 70), (24, 150), (-44, 164), (50, 178)],
    "chain_wraith": [(36, 140), (30, 156), (-4, 170), (-20, 186), (62, 190), (-60, 152), (-68, 182), (80, 142)],
    "bloodbound_knight": [(-40, 240), (-20, 266), (14, 272), (36, 292), (6, 312), (-4, 340), (-46, 438), (-52, 446),
                          (-8, 454), (30, 461), (-30, 552), (28, 556)],
    "eye_acolyte": [(-66, 230), (54, 256), (-58, 316), (20, 300), (-40, 432), (-82, 446), (62, 498), (0, 571)],
    "gatewarden": [(0, 368)],
}
# every place that must be reachable on foot
TARGETS = {"Ash Gate": (14, 116, 15), "Chain Gate": (-5, 214, 24), "Keep Gate": (0, 390, 60)}
for quest, spurs in SPURS.items():
    if quest != "9":  # the treasury lies inside the Keep (phase 5)
        for i, spur in enumerate(spurs):
            TARGETS[f"quest {quest} place {i + 1}"] = (*spur[-1], None)


class Isle:
    c = c

    def __init__(self):
        self.heights_to_reach = {}
        self.beacons = []
        self.w = c.make_world(SIZE)
        self.rng = random.Random(1904)
        self.plan = rift_keep.Plan(c, self.w, OX, OZ, self.rng)
        self.noise = c.noise2(77)
        self.way = []  # (points, half width): kept clear of everything strewn about

    def at(self, x, z, h):
        return self.plan.at(x, z, h)

    def near_way(self, x, z, margin):
        """Whether the grid column (x, z) lies within ``margin`` of any way."""
        px, pz = x - OX, z - OZ
        for pts, _ in self.way:
            for (ax, az, _h), (bx, bz, _i) in zip(pts, pts[1:]):
                dx, dz = bx - ax, bz - az
                t = max(0, min(1, ((px - ax) * dx + (pz - az) * dz) / (dx * dx + dz * dz or 1)))
                if math.hypot(px - ax - dx * t, pz - az - dz * t) < margin:
                    return True
        return False

    def ground(self, x, z):
        return c.top_of(self.w, x, z, c.SEA + 52)

    def free_spot(self, x, z):
        y = self.ground(x, z)
        return y if y is not None and y >= c.SEA else None

    # ------------------------------------------------------------ the land

    def land(self, poly, top, noise=None):
        self.plan.land(poly, top, noise or self.noise)

    def heights(self, zone_path):
        """Ground that follows the way's heights: each column takes the height of the way nearest to it."""
        def at(x, z):
            best = None
            for (ax, az, ah), (bx, bz, bh) in zip(zone_path, zone_path[1:]):
                dx, dz = bx - ax, bz - az
                t = max(0, min(1, ((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz or 1)))
                d = math.hypot(x - ax - dx * t, z - az - dz * t)
                if best is None or d < best[0]:
                    best = (d, ah + (bh - ah) * t)
            return best
        return at

    def terrain(self, poly, zone_path, rough, surface_mix):
        near = self.heights(zone_path)
        xs = range(min(p[0] for p in poly) - 6, max(p[0] for p in poly) + 7)
        zs = range(min(p[1] for p in poly) - 6, max(p[1] for p in poly) + 7)
        gx, gz = np.meshgrid(np.array(xs), np.array(zs), indexing="ij")
        edge = rift_keep._inside(poly, gx.astype(float), gz.astype(float))
        for i, x in enumerate(xs):
            for j, z in enumerate(zs):
                e = edge[i, j] + (self.noise(x / 7.0, z / 7.0) - 0.5) * 9
                if e <= -4:
                    continue
                d, h = near(x, z)
                h += rough * max(0, min(1, (d - 6) / 10)) * (self.noise(x / 9.0 + 3, z / 9.0) - 0.35) * 2
                if e < 4:
                    h *= max(0.35, (e + 4) / 8)
                top = int(round(max(1, h)))
                self.plan.fill(x, z, -c.SEA, x, z, top, "ashstone")
                surface = surface_mix(x, z)
                if surface:
                    self.plan.set(x, z, top, surface)

    # ------------------------------------------------------------ the way

    def lay(self, pts, half, floor="tiles", rail=False, under=None):
        """A way you can always walk: a floor rising half a block at a time, headroom cleared above it, and a wall
        where it hangs over a drop. ``under`` fills beneath it down so many blocks (a causeway's body)."""
        self.way.append((pts, half))
        cells = {}
        for (ax, az, ah), (bx, bz, bh) in zip(pts, pts[1:]):
            steps = int(math.hypot(bx - ax, bz - az) * 3) + 1
            ux, uz = (bx - ax), (bz - az)
            length = math.hypot(ux, uz) or 1
            for s in range(steps + 1):
                t = s / steps
                x, z, h = ax + ux * t, az + uz * t, ah + (bh - ah) * t
                reach = int(half) + 2
                for dx in range(-reach, reach + 1):
                    for dz in range(-reach, reach + 1):
                        cx, cz = int(round(x)) + dx, int(round(z)) + dz
                        d = math.hypot(cx - x, cz - z)
                        if d <= half + 0.3 and (cells.get((cx, cz), (9e9,))[0] > d):
                            cells[(cx, cz)] = (d, h)
        for (x, z), (_d, h) in cells.items():
            double = int(round(h * 2))  # heights in half blocks
            top = double // 2
            gx, gy, gz = self.at(x, z, top)
            if under is None:
                self.w.fill((gx, gy - 3, gz), (gx, gy, gz), "riftbrick")
            else:
                self.w.fill((gx, gy - under, gz), (gx, gy, gz), "riftbrick")
            self.w.set(gx, gy, gz, floor)
            self.w.fill((gx, gy + 1, gz), (gx, gy + 4, gz), None)
            if double % 2:
                self.w.set(gx, gy + 1, gz, "slab")
        return cells

    def railings(self, cells):
        """Walls along the edges of a way wherever the drop beside it is deep."""
        for (x, z), (_d, h) in cells.items():
            for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, nz = x + dx, z + dz
                if (nx, nz) in cells:
                    continue
                gx, gy, gz = self.at(nx, nz, int(h))
                if all(self.w.grid[gx, y, gz] == 0 for y in range(max(0, gy - 4), gy + 3)):
                    self.w.set(gx, gy, gz, "riftbrick")
                    self.w.set(gx, gy + 1, gz, "wall")

    def lamps(self, pts, every, off):
        along = 0
        for (ax, az, ah), (bx, bz, bh) in zip(pts, pts[1:]):
            length = math.hypot(bx - ax, bz - az)
            nx, nz = (bz - az) / length, -(bx - ax) / length
            while along < length:
                t = along / length
                side = 1 if int((along + ax) / every) % 2 else -1
                x, z = round(ax + (bx - ax) * t + nx * off * side), round(az + (bz - az) * t + nz * off * side)
                if not self.near_way(OX + x, OZ + z, off - 0.8):
                    gx, gy, gz = self.at(x, z, int(ah + (bh - ah) * t))
                    base = self.ground(gx, gz)
                    if base is not None and abs(base - gy) <= 3:
                        c.pillar(self.w, gx, gz, base + 1, gy + 1, False)
                        self.w.set(gx, gy + 2, gz, "wall")
                        c.lantern(self.w, gx, gy + 3, gz)
                along += every
            along -= length

    # ------------------------------------------------------------ zone 1

    def ashen_shore(self):
        zone = PATH[:6]
        self.terrain(SHORE, [(0, -4, 4)] + zone, 5, lambda x, z: "ash" if self.noise(x / 5.0 + 9, z / 5.0) > 0.42
                     else "fissure" if self.noise(x / 3.1, z / 3.1 + 5) > 0.82 else None)
        for spur in SPURS["6"]:  # the three glowing fields of quest 6
            end = spur[-1]
            h = self.heights(zone)(*end)[1]
            for dx in range(-9, 10):
                for dz in range(-9, 10):
                    if math.hypot(dx, dz) <= 8.5:
                        x, z = end[0] + dx, end[1] + dz
                        self.plan.fill(x, z, -c.SEA, x, z, int(h), "ashstone")
                        self.plan.fill(x, z, int(h) + 1, x, z, int(h) + 5, None)
                        if self.rng.random() < 0.3:
                            self.plan.set(x, z, int(h), "fissure")
            self.plan.light(end[0], end[1], int(h) + 2, c.EMBER, 12)
        cells = self.lay(zone, 2.6)
        for spur in SPURS["6"]:
            base = self.heights(zone)(*spur[0])[1]
            end = self.heights(zone)(*spur[-1])[1]
            pts = [(x, z, base + (end - base) * i / (len(spur) - 1)) for i, (x, z) in enumerate(spur)]
            cells.update(self.lay(pts, 1.6, "cobble"))
        cut = SHORTCUTS[0]
        self.lay([(*cut[0], 9), (*cut[1], 6)], 1.2, "cobble")
        # the arrival ring
        ax, az, ah = ARRIVAL
        for dx in range(-7, 8):
            for dz in range(-7, 8):
                r = math.hypot(dx, dz)
                if r <= 6.4:
                    self.plan.fill(ax + dx, az + dz, -c.SEA, ax + dx, az + dz, ah, "riftbrick")
                    self.plan.set(ax + dx, az + dz, ah, "mosaic" if r < 2.4 else "rune" if r > 5.2 and
                                  (dx + dz) % 3 == 0 else "chiseled" if r > 4.2 else "tiles")
                    self.plan.fill(ax + dx, az + dz, ah + 1, ax + dx, az + dz, ah + 9, None)
        self.way.append(([(ax - 1, az, ah), (ax + 1, az, ah)], 7))
        gx, gy, gz = self.at(ax + 5, az - 2, ah + 1)
        c.reliquary(self.w, gx, gy, gz)
        for side in (-1, 1):
            gx, gy, gz = self.at(ax + side * 6, az + 5, ah + 1)
            self.w.set(gx, gy, gz, "brazier")
            self.w.light((gx + .5, gy + 2, gz + .5), c.EMBER, 14)
        self.lamps(zone, 17, 4)
        # the Fallen Colossus, the bones of the beast and the two watchers before the gate
        gx, gy, gz = self.at(-72, 32, 7)
        c.colossus(self.w, gx, gy, gz, math.radians(48), self.rng)
        # the Bone Road: the way runs in under the ribs of something enormous
        gx, gy, gz = self.at(-12, 96, 12)
        c.ribcage(self.w, gx + 20, gy, gz - 4, gz + 12, self.rng, 10, 14)
        gx, gy, gz = self.at(30, 70, 9)
        c.beast_skull(self.w, gx, gy, gz, self.rng, 0.8, math.radians(84))
        for dx in (-17, 19):
            gx, gy, gz = self.at(GATE_A[0] + dx, GATE_A[1] - 12, 9)
            c.sentinel(self.w, gx, gy, gz, 30, self.rng, lamp=False)
        self.gate_wall(GATE_A, -30, 40, 10, 4, 9)

    def gate_wall(self, gate, west, east, height, half, rise):
        """A wall across a neck of land with the gate in it. The gate stands open until the quests close it."""
        x0, z0, h0 = gate
        for x in range(west, east + 1):
            if abs(x - x0) <= half + 3:
                continue
            gx, gy, gz = self.at(x, z0, h0)
            if self.ground(gx, gz) is None:
                continue
            top = h0 + height + int(3 * self.noise(x / 4.0, 5))
            self.plan.fill(x, z0, -2, x, z0 + 1, top, "riftbrick")
        gx, gy, gz = self.at(x0, z0 - 1, h0 + 1)
        c.arch_gate(self.w, gx, gy, gz, half, rise, self.rng, 4, open_=False)
        for dx in (-half - 7, half + 7):
            self.plan.tower(x0 + dx, z0 + 1, 3, 2, h0 + height + 9, 11)

    # ------------------------------------------------------------ zone 2

    def arched_bridge(self, a, b, half):
        """A straight stone bridge on one broad arch between two stacks."""
        (ax, az, ah), (bx, bz, bh) = a, b
        length = math.hypot(bx - ax, bz - az)
        ux, uz = (bx - ax) / length, (bz - az) / length
        for k in range(int(length * 3) + 1):
            t = k / (length * 3)
            h = ah + (bh - ah) * t
            span = max(0.0, min(1.0, (t * length - 5) / max(1.0, length - 10)))
            drop = 3 + int(round((1 - math.sqrt(max(0, 1 - (span * 2 - 1) ** 2))) * 9))
            pier = t * length < 5 or t * length > length - 5
            for off in range(-int(half) - 1, int(half) + 2):
                x, z = ax + ux * length * t + uz * off, az + uz * length * t - ux * off
                low = -2 if pier else int(h) - drop
                self.plan.fill(round(x), round(z), low, round(x), round(z), int(h) - 1, "riftbrick")

    def chain_bridges(self):
        zone = [(14, 112, 15)] + PATH[6:12] + [(-5, 214, 24)]
        for x, z, h in STACKS[:6]:
            self.stack(x, z, 9, h - 1)
        for x, z, h in STACKS[6:]:
            self.stack(x, z, 8, h - 1)
        for a, b in zip(zone, zone[1:]):
            self.arched_bridge(a, b, 3)
        cells = self.lay(zone, 3.2, under=2)
        for spur, (sx, sz, sh) in zip(SPURS["7"], (STACKS[6], STACKS[7], STACKS[8], STACKS[9])):
            start = min(zone, key=lambda p: math.hypot(p[0] - spur[0][0], p[1] - spur[0][1]))
            h0, h1 = start[2], sh + 2
            pts = [(*spur[0], h0), (*spur[1], (h0 + h1) / 2), (sx, sz, h1)]
            for a, b in zip(pts, pts[1:]):
                self.arched_bridge(a, b, 1)
            cells.update(self.lay(pts, 1.4, under=2))
            for dx in range(-5, 6):  # the beacon's own floor, and its fire
                for dz in range(-5, 6):
                    if math.hypot(dx, dz) <= 5.2:
                        self.plan.fill(sx + dx, sz + dz, int(h1) - 3, sx + dx, sz + dz, int(h1), "tiles")
                        self.plan.fill(sx + dx, sz + dz, int(h1) + 1, sx + dx, sz + dz, int(h1) + 6, None)
            for dx, dz in ((-4, -3), (4, -3), (-4, 3), (4, 3)):
                gx, gy, gz = self.at(sx + dx, sz + dz, int(h1) + 1)
                c.pillar(self.w, gx, gz, gy, gy + 3)
            # beside the way's end, so that one can stand on the spot
            gx, gy, gz = self.at(sx + 2, sz + 2, int(h1) + 1)
            self.w.set(gx, gy, gz, "chiseled")
            self.w.set(gx, gy + 1, gz, "brazier")
            self.beacons.append((gx, gy + 1, gz))
            self.w.light((gx + .5, gy + 3, gz + .5), c.EMBER, 14)
        self.railings(cells)
        self.lamps(zone, 14, 4)
        # the Hanging Stone, held over the water on chains
        hx, hz, hh = 34, 178, 62
        gx, gy, gz = self.at(hx, hz, hh)
        c.floating_rock(self.w, gx, gy, gz, 10, self.rng)
        for end in ((hx + 46, hz + 10, 118), (hx - 40, hz - 4, 116), (6, 170, 17), (62, 196, -2), (58, 158, -2)):
            c.chain_line(self.w, self.at(hx, hz, hh - (8 if end[2] < 30 else -3)), self.at(*end), 4, 4.5)
        self.gate_wall(GATE_B, -16, 8, 9, 3, 9)

    def stack(self, x, z, r, h):
        """A pillar of rock standing in the Ichor, broader at its foot."""
        for y in range(-c.SEA, int(h) + 1):
            grow = 1.0 + max(0, h - y) * 0.012 + (self.noise(y / 3.0, x) - 0.5) * 0.4 + max(0, 3 - y) * 0.12
            reach = int(r * grow * 1.3) + 1
            for dx in range(-reach, reach + 1):
                for dz in range(-reach, reach + 1):
                    if math.hypot(dx, dz) <= r * grow * (0.8 + 0.35 * self.noise((x + dx) / 3.2, (z + dz) / 3.2)):
                        self.plan.set(x + dx, z + dz, y, "ashstone")

    # ------------------------------------------------------------ zone 3

    def outer_ward(self):
        zone = [(-5, 214, 24)] + PATH[12:19] + [(0, 353, 45)]
        ward = rift_keep.WARD
        self.terrain(ward, zone, 3, lambda x, z: "ash" if self.noise(x / 5.0 + 2, z / 5.0) > 0.6
                     else "tiles" if self.noise(x / 11.0, z / 11.0) > 0.45 else None)
        cells = self.lay(zone, 3.6)
        for spur in SPURS["8"]:
            start = min(zone, key=lambda p: math.hypot(p[0] - spur[0][0], p[1] - spur[0][1]))
            end_h = self.heights(zone)(*spur[-1])[1]
            pts = [(x, z, start[2] + (end_h - start[2]) * i / (len(spur) - 1)) for i, (x, z) in enumerate(spur)]
            cells.update(self.lay(pts, 2.0, "cobble"))
        for cut, heights in zip(SHORTCUTS[1:], ((29, 26), (40, 34))):
            self.lay([(*cut[0], heights[0]), (*cut[1], heights[1])], 1.2, "cobble")
        self.railings(cells)
        # ruins, kept off every way
        placed = []
        for _ in range(500):
            x, z = self.rng.randrange(-74, 70), self.rng.randrange(222, 338)
            wx, wz = self.rng.randrange(7, 13), self.rng.randrange(7, 13)
            gx, gz = OX + x, OZ + z
            if any(x < px + pw + 2 and px < x + wx + 2 and z < pz + pd + 2 and pz < z + wz + 2
                   for px, pz, pw, pd in placed):
                continue
            if any(self.near_way(gx + i, gz + j, 5.5) for i in range(0, wx + 1, 2) for j in range(0, wz + 1, 2)):
                continue
            levels = [self.ground(gx + i, gz + j) for i in (0, wx // 2, wx) for j in (0, wz // 2, wz)]
            if any(v is None or v < c.SEA + 12 for v in levels) or max(levels) - min(levels) > 3:
                continue
            base = min(levels)
            self.w.fill((gx, base + 1, gz), (gx + wx, base + 16, gz + wz), None)
            c.house(self.w, gx, gx + wx, gz, gz + wz, base, self.rng, self.rng.randrange(6, 15),
                    gx if x > 0 else gx + wx)
            placed.append((x, z, wx, wz))
            if len(placed) % 6 == 0:
                c.banner(self.w, gx + wx // 2, base + 7, gz - 1, 5, "s", 2)
        for spur in SPURS["8"]:  # a ruin's floor and its reliquary where each Seal Fragment lies
            x, z = spur[-1]
            h = int(round(self.heights(zone)(x, z)[1]))
            gx, gy, gz = self.at(x + 3, z + 3, h + 1)
            c.reliquary(self.w, gx, gy, gz)
            for dx, dz in ((-4, -4), (4, -4), (-4, 4)):
                px, py, pz = self.at(x + dx, z + dz, h + 1)
                c.pillar(self.w, px, pz, py, py + self.rng.randrange(2, 6))
        # the broken Bell Tower, and its top lying across the street
        bx, bz = -30, 322
        base = int(self.heights(zone)(bx, bz)[1])
        self.plan.tower(bx, bz, 6, base - 6, base + 34, 0)
        self.plan.fill(bx - 7, bz - 7, base + 25, bx + 7, bz - 5, base + 31, None)
        self.lamps(zone, 18, 5)
        # over the causeway and in through the Keep Gate, cut through whatever the crag raised across it
        self.lay([(0, 346, 43), (0, 386, 62), (0, 404, 62)], 3.6, under=2)

    # ------------------------------------------------------------ what grows and lies about

    def strew(self):
        w, rng = self.w, self.rng
        off_way = lambda x, z: self.near_way(x, z, 4.2)
        for x0, x1, z0, z1, kinds, count, trees in (
                (-70, 70, 4, 106, ("thorn", "thorn", "thorn", "rubble", "rubble", "crystal", "cap", "skull"), 620, 46),
                (-80, 80, 140, 205, ("crystal", "cap", "thorn", "rubble"), 130, 4),
                (-76, 72, 220, 346, ("rubble", "rubble", "rubble", "thorn", "skull", "skulls", "cap", "candles"), 520,
                 14)):
            c.scatter(w, rng, (OX + x0, OX + x1), (OZ + z0, OZ + z1), kinds, count, self.free_spot, off_way)
            made = 0
            for _ in range(trees * 8):
                if made >= trees:
                    break
                gx, gz = OX + rng.randrange(x0, x1), OZ + rng.randrange(z0, z1)
                y = self.free_spot(gx, gz)
                if y is None or self.near_way(gx, gz, 6) or not c.free(w, gx, y + 3, gz):
                    continue
                c.dead_tree(w, gx, y + 1, gz, rng, rng.randrange(6, 11))
                made += 1
        for x, z in ((-10, 62), (30, 100), (-40, 256), (26, 296)):
            gx, gz = OX + x, OZ + z
            y = self.free_spot(gx, gz)
            if y is not None and not self.near_way(gx, gz, 5):
                c.gibbet_post(w, gx, y + 1, gz, 1, rng)

    def clear_way(self):
        """Last of all, nothing may stand in the way: whatever a later builder dropped there is taken out again."""
        w = self.w
        grid = w.grid
        soft = {w.ids[n] for n in ("log", "trunk", "branch_x", "branch_z", "knee_x", "knee_z", "twig", "rubble", "thorn",
                                    "crystal", "cap", "skull", "skulls", "candles", "ashstone", "riftbrick", "cracked",
                                    "ash", "bleeding", "chiseled", "pillar", "wall", "wall_x", "wall_z", "slab_top",
                                    "arcade", "tiles", "cobble")}
        for pts, half in self.way:
            for (ax, az, ah), (bx, bz, bh) in zip(pts, pts[1:]):
                steps = int(math.hypot(bx - ax, bz - az) * 2) + 1
                for s in range(steps + 1):
                    t = s / steps
                    x, z, h = ax + (bx - ax) * t, az + (bz - az) * t, ah + (bh - ah) * t
                    gx, gy, gz = self.at(round(x), round(z), int(round(h * 2)) // 2)
                    inner = max(0, int(half) - 1)
                    for dx in range(-inner, inner + 1):
                        for dz in range(-inner, inner + 1):
                            for dy in range(2, 5):
                                if grid[gx + dx, gy + dy, gz + dz] in soft:
                                    grid[gx + dx, gy + dy, gz + dz] = 0

    def bar_gates(self):
        """The cells each gate fills when it is shut: every opening in its span. They are not part of the island's
        blocks; the game sets them and takes them away."""
        self.bars = {}
        for gate, ((x, z, floor), half, high, axis) in BARS.items():
            cells = []
            for off in range(-half, half + 1):
                for h in range(floor - 1, floor + high):
                    cell = self.at(x + off, z, h) if axis == "x" else self.at(x, z + off, h)
                    if self.w.grid[cell] == 0:
                        cells.append(cell)
            self.bars[gate] = cells

    def build(self):
        self.plan.build()
        self.ashen_shore()
        self.chain_bridges()
        self.outer_ward()
        places, self.heights_to_reach = rift_keep_inside.way_through(self)
        TARGETS.update({name: (*at, None) for name, at in places.items()})
        self.strew()
        self.clear_way()
        c.weather(self.w, waterline=c.SEA, high_soot=0.03, seed=21)
        self.bar_gates()
        return self


# ---------------------------------------------------------------- can it be walked?

def walkable(isle, start=None, goal=None, record=None, shut=()):
    """Breadth first over the places one can stand, moving as a player does without building: a step or a jump up one
    block, down at most three, never through anything solid. Returns the reached feet positions."""
    w = isle.w
    passable = ["rubble", "thorn", "crystal", "cap", "skull", "skulls", "candles", "flame", "sconce_s", "sconce_n",
                "sconce_e", "sconce_w", "ichor", "channel", "ichorfall"]
    passable += [n for n in w.ids if n.startswith(("banner", "drape", "vine"))]
    block = np.ones(len(w.models), bool)
    block[0] = False
    for name in passable:
        if name in w.ids:
            block[w.ids[name]] = False
    solid = block[w.grid]
    for gate in shut:
        for cell in isle.bars[gate]:
            solid[cell] = True
    slab = w.grid == w.ids["slab"]
    deadly = np.isin(w.grid, [w.ids[n] for n in ("ichor", "channel", "ichorfall") if n in w.ids])

    def stands(x, y, z):
        """Feet in cell y: something under them, room for the body."""
        if not (1 <= x < SIZE[0] - 1 and 2 <= y < SIZE[1] - 3 and 1 <= z < SIZE[2] - 1) or y <= c.SEA:
            return False
        if slab[x, y, z]:  # standing on the half block in this cell
            return not solid[x, y + 1, z] and not solid[x, y + 2, z]
        return bool(solid[x, y - 1, z]) and not solid[x, y, z] and not solid[x, y + 1, z] and not deadly[x, y, z]

    if start is None:
        start = isle.at(ARRIVAL[0], ARRIVAL[1], ARRIVAL[2] + 1)
        assert stands(*start), "the arrival is not a place to stand"
    seen = {start}
    queue = deque(seen)
    while queue:
        x, y, z = queue.popleft()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1, -2, -3):
                n = (x + dx, y + dy, z + dz)
                if not stands(*n) or (record is None and n in seen):
                    continue
                if dy > 0 and solid[x, y + 2, z]:
                    continue
                if record is not None:  # every move counts, also onto places already found
                    record[n].append((x, y, z))
                    if n in seen:
                        break
                seen.add(n)
                if n == goal:
                    return seen
                queue.append(n)
                break
    return seen


def check(isle):
    """Walks the whole island. Fails if a gate or quest place cannot be reached and walked home from. Returns the spots
    walked and, among them, the traps: spots one can get to (by dropping) with no way back, which the game must know."""
    edges = collections.defaultdict(list)  # to -> where one came from
    seen = walkable(isle, record=edges)
    home = isle.at(ARRIVAL[0], ARRIVAL[1], ARRIVAL[2] + 1)
    back, queue = {home}, deque([home])
    while queue:
        for came in edges[queue.popleft()]:
            if came not in back:
                back.add(came)
                queue.append(came)
    columns = {}
    for x, y, z in back:
        columns.setdefault((x - OX, z - OZ), []).append(y - c.SEA)
    missing = []
    for name, (x, z, _h) in TARGETS.items():
        need = isle.heights_to_reach.get(name)
        if not any(need is None or any(abs(h - need - 1) <= 1 for h in columns[(x + dx, z + dz)])
                   for dx in range(-3, 4) for dz in range(-3, 4) if (x + dx, z + dz) in columns):
            near = min(columns, key=lambda p: math.hypot(p[0] - x, p[1] - z))
            missing.append(f"{name} at {(x, z)}: walked there and home no closer than {near}")
    assert not missing, "the way cannot be walked:\n  " + "\n  ".join(missing)
    # every gate must hold: with it shut, what lies behind it cannot be reached
    for gate, behind in BEHIND.items():
        x, z, _h = TARGETS[behind]
        got = walkable(isle, shut=(gate,))
        need = isle.heights_to_reach.get(behind)
        leaked = [p for p in got if abs(p[0] - OX - x) <= 3 and abs(p[2] - OZ - z) <= 3
                  and (need is None or abs(p[1] - c.SEA - need - 1) <= 1)]
        assert not leaked, f"gate {gate} does not hold: {behind} can still be walked to"
    return seen, seen - back


def features(isle, good):
    """What the game needs to know of the island besides its blocks, in the game's terms."""
    w = isle.w
    game = lambda x, y, z: [int(x - OX), int(y - c.SEA + GAME_SEA), int(-(z - OZ))]
    reliquaries = []
    for x, y, z in np.argwhere(np.isin(w.grid, [w.ids["reliquary"], w.ids["reliquary_open"]])):
        px, pz, h = int(x - OX), int(z - OZ), int(y - c.SEA)
        zone = 5 if h >= 175 and pz > 505 else 4 if pz >= 386 else 3 if pz >= 212 else 2 if pz >= 112 else 1
        kind = "loot"
        if zone == 3 and any(math.hypot(px - s[-1][0], pz - s[-1][1]) < 8 for s in SPURS["8"]):
            kind = "seal"
        if zone == 4 and math.hypot(px + 87, pz - 443) < 3:
            kind = "sigil"
        reliquaries.append({"pos": game(x, y, z), "zone": zone, "kind": kind})
    kinds = [r["kind"] for r in reliquaries]
    assert kinds.count("seal") == 3 and kinds.count("sigil") == 1, f"quest reliquaries: {kinds}"
    spawns = []
    for kind, places in POSTS.items():
        for px, pz in places:
            best = min((s for s in good if abs(s[0] - OX - px) <= 12 and abs(s[2] - OZ - pz) <= 12),
                       key=lambda s: (math.hypot(s[0] - OX - px, s[2] - OZ - pz), -s[1], s), default=None)
            assert best, f"nowhere to stand for a {kind} near {(px, pz)}"
            spawns.append({"kind": kind, "pos": game(*best)})
    ax, az, ah = ARRIVAL
    keeper = min(good, key=lambda s: (math.hypot(s[0] - OX - (ax - 4), s[2] - OZ - (az + 2)),
                                      abs(s[1] - c.SEA - ah - 1)))
    gates = {}
    for gate, cells in isle.bars.items():
        span = BARS[gate][3]
        sides = "east=true,west=true" if span == "x" else "north=true,south=true"
        gates[gate] = {"state": M + f"rift_grate[{sides}]", "cells": [v for cell in cells for v in game(*cell)]}
    return {"reliquaries": reliquaries, "beacons": [game(*b) for b in isle.beacons], "spawns": spawns,
            "keeper": game(*keeper), "gates": gates}


# ---------------------------------------------------------------- writing it out

BRANCHY = ("log", "trunk", "branch_x", "branch_z", "knee_x", "knee_z", "twig")
DIRS = {"east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0), "south": (0, 0, -1),
        "north": (0, 0, 1)}  # the map counts z northwards, the game southwards
BY_TEXTURE = {side: block for block, (_n, side, *_t) in blocks.CUBES.items()}
BY_TEXTURE.update({"shingles": "bloodslate_shingles", "ashtiles": "riftbrick_tiles"})
FIXED = {
    "window": "blood_glass[arched=false]", "window_top": "blood_glass[arched=true]",
    "log": "charred_deadwood[axis=y]", "pillar": "riftbrick_pillar[axis=y]", "trunk": "rift_limb[axis=y]",
    "ichor": "ichor", "channel": "ichor", "ichorfall": "ichor", "slab": "riftbrick_slab[type=bottom]",
    "slab_top": "riftbrick_slab[type=top]", "grate_x": "rift_grate[east=true,west=true]",
    "grate_z": "rift_grate[north=true,south=true]", "chain": "rift_chain[axis=y]",
    "great_chain": "rift_chain[axis=y]", "lantern": "blood_lantern[hanging=false]",
    "hanging_lantern": "blood_lantern[hanging=true]", "brazier": "watch_beacon[facing=south]",
    "candles": "rift_candles[facing=south]", "skull": "rift_skull[facing=south]",
    "skulls": "rift_skull_pile[facing=south]", "rubble": "rift_rubble[facing=south]",
    "crystal": "blood_crystal[facing=south]", "cap": "ember_cap[facing=south]", "thorn": "ash_thorn[facing=south]",
    "cage": "rift_gibbet[facing=south]", "fang_down": "bone_fang[hanging=true]",
    "fang_up": "bone_fang[hanging=false]", "reliquary": "rift_reliquary[facing=south,open=false]",
    "reliquary_open": "rift_reliquary[facing=south,open=true]",
}
CLOTH = {"banner_top": ("eye_banner", "top", "false"), "banner_mid": ("eye_banner", "middle", "false"),
         "banner_end": ("eye_banner", "end", "false"), "banner_eye": ("eye_banner", "middle", "true"),
         "drape": ("rift_drape", "middle", "false"), "drape_end": ("rift_drape", "end", "false")}
WAYS = {"n": "north", "s": "south", "e": "east", "w": "west"}


def state(name):
    if name in BY_TEXTURE:
        return M + BY_TEXTURE[name]
    if name in FIXED:
        return M + FIXED[name]
    if name == "flame":
        return None
    head, _, way = name.rpartition("_")
    way = WAYS[way]
    if head == "stair":
        return M + f"riftbrick_stairs[facing={way}]"
    if head == "sconce":
        return M + f"eye_sconce[facing={way}]"
    if head == "vine":
        return M + f"gore_vine[facing={way}]"
    block, part, emblem = CLOTH[head]
    return M + f"{block}[facing={way},part={part},emblem={emblem}]"


def export(isle, traps, extra):
    """Every block anyone could ever see (the buried ones are left out), the lamps' hidden lights, and the great
    chains' ends. Positions are the game's, from the island's middle: x east, y from the world's floor, z south."""
    w = isle.w
    grid = w.grid
    names = {i: n for n, i in w.ids.items()}
    solid = np.array(w.solid)[grid]
    buried = np.zeros_like(solid)
    inner = (slice(1, -1),) * 3
    buried[inner] = solid[inner] & solid[:-2, 1:-1, 1:-1] & solid[2:, 1:-1, 1:-1] & solid[1:-1, :-2, 1:-1] \
        & solid[1:-1, 2:, 1:-1] & solid[1:-1, 1:-1, :-2] & solid[1:-1, 1:-1, 2:]
    palette, cells = {}, {}
    walls = ("wall", "wall_x", "wall_z", "wall_run_x")
    wallish = {w.ids[n] for n in walls}
    shown = np.argwhere((grid > 0) & ~buried)
    shown = shown[shown[:, 1] >= c.SEA]  # under the Ichor's surface the sea itself hides everything
    for x, y, z in shown:
        name = names[int(grid[x, y, z])]
        if name in ("branch_x", "branch_z", "knee_x", "knee_z", "twig"):
            joins = [f"{side}=true" for side, (dx, dy, dz) in DIRS.items()
                     if names.get(int(grid[x + dx, y + dy, z + dz])) in BRANCHY]
            block = M + "rift_branch" + (f"[{','.join(joins)}]" if joins else "")
        elif name in walls:  # a wall reaches to the walls and full blocks beside it
            sides = []
            for side, (dx, dy, dz) in DIRS.items():
                if dy == 0:
                    other = int(grid[x + dx, y, z + dz])
                    if other in wallish or w.solid[other]:
                        sides.append(f"{side}=low")
            straight = sorted(sides) in (["east=low", "west=low"], ["north=low", "south=low"])
            block = M + f"riftbrick_wall[{','.join(sides + ['up=' + ('false' if straight else 'true')])}]"
        else:
            block = state(name)
        if block:
            cells[(int(x) - OX, int(y) - c.SEA + GAME_SEA, -(int(z) - OZ))] = palette.setdefault(block, len(palette))
    for pos, _colour, radius in w.lights:
        gx, gy, gz = (int(math.floor(v)) for v in pos)
        key = (gx - OX, gy - c.SEA + GAME_SEA, -(gz - OZ))
        level = min(15, int(round(radius)))
        barred = any((gx, gy, gz) in cells_ for cells_ in map(set, isle.bars.values()))
        if not barred and key[1] > GAME_SEA and 0 <= gx < SIZE[0] and 0 <= gy < SIZE[1] and 0 <= gz < SIZE[2] and grid[gx, gy, gz] == 0:
            cells[key] = palette.setdefault(f"minecraft:light[level={level}]", len(palette))
    top = max(y for _x, y, _z in cells)
    assert top < 320, f"the island reaches y {top}, above the world"
    point = lambda p: [round(p[0] - OX, 2), round(p[1] - c.SEA + GAME_SEA, 2), round(-(p[2] - OZ), 2)]
    # feet cells with no way home, in the game's terms, three numbers each
    lost = [v for x, y, z in sorted(traps) for v in (x - OX, y - c.SEA + GAME_SEA, -(z - OZ))]
    head = json.dumps({**extra, "traps": lost, "palette": [b for b, _ in sorted(palette.items(), key=lambda kv: kv[1])],
                       "chains": [{"from": point(a), "to": point(b), "sag": round(sag, 2), "link": link}
                                  for a, b, sag, link in w.chains]}).encode()
    # nearest the arrival first, a column of a chunk at a time, so one can walk while the rest rises
    order = sorted(cells.items(), key=lambda kv: (int(math.hypot((kv[0][0] >> 4) * 16 + 8 - ARRIVAL[0],
                                                                 (kv[0][2] >> 4) * 16 + 8 + ARRIVAL[1]) // 24),
                                                  kv[0][0] >> 4, kv[0][2] >> 4, kv[0][1]))
    # the client draws the great chains itself, so it gets their ends too
    (ASSETS / "rift_chains.json").write_text(json.dumps(json.loads(head)["chains"], separators=(",", ":")) + "\n",
                                            encoding="utf-8")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    body = bytearray(struct.pack(">i", len(head)) + head + struct.pack(">i", len(order)))
    for (x, y, z), i in order:
        body += struct.pack(">hhhh", x, y, z, i)
    OUT.write_bytes(gzip.compress(bytes(body), 9, mtime=0))
    xs, zs = [k[0] for k in cells], [k[2] for k in cells]
    return len(cells), len(palette), (min(xs), max(xs), min(zs), max(zs), top)


def map_picture(isle, seen, path):
    """The island from above, with every place that can be walked to marked, to check it by eye."""
    from PIL import Image
    grid = isle.w.grid
    height = grid.shape[1] - 1 - np.argmax(grid[:, ::-1, :] > 0, axis=1)
    any_ = (grid > 0).any(axis=1) & (height > c.SEA - 1)
    shade = np.clip(40 + (height - c.SEA) * 1.4, 0, 255)
    img = np.zeros((SIZE[0], SIZE[2], 3), np.uint8)
    img[...] = (60, 4, 6)
    img[any_] = np.stack([shade, shade * 0.85, shade * 0.85], -1)[any_].astype(np.uint8)
    for x, _y, z in seen:
        img[x, z] = (255, 200, 60)
    for x, z, _h in TARGETS.values():
        img[OX + x - 2:OX + x + 3, OZ + z - 2:OZ + z + 3] = (80, 255, 140)
    Image.fromarray(img.transpose(1, 0, 2)[::-1], "RGB").resize((SIZE[0] * 3, SIZE[2] * 3), Image.NEAREST).save(path)


def silhouette():
    """The Keep as it looks from far down the island, on a clear background, for the sky to hang where the real one is
    too far to be seen: near black, only what burns in it keeping its colour."""
    from PIL import Image

    from rift_mock import render
    w = c.make_world((300, c.SEA + 274, 252))
    plan = rift_keep.Plan(c, w, 150, -360, random.Random(1904))
    plan.build()
    c.weather(w, foot=c.SEA + 62, waterline=c.SEA, high_soot=0.03, seed=21)
    w.chains = []  # the real ones are drawn by themselves
    middle = plan.at(0, 490, CARD_MIDDLE)
    key = (255, 0, 255)
    picture = render(w, (middle[0], middle[1], -800), middle, (CARD_PIXELS, CARD_PIXELS), ortho=CARD_BLOCKS / 2,
                     background=key, ambient=(150, 110, 104), smooth=1)
    px = np.array(picture).astype(float)
    clear = (np.abs(px - key).sum(-1) < 6)
    burns = (px[..., 0] > 150) & (px[..., 0] > px[..., 2] * 1.6)
    dark = px * 0.22 + np.array((18, 2, 4)) * 0.78
    out = np.dstack([np.where(burns[..., None], px, dark), np.where(clear, 0, 255)]).clip(0, 255).astype(np.uint8)
    Image.fromarray(out, "RGBA").save(ASSETS / "textures/environment/rift/keep.png")


def main():
    isle = Isle().build()
    seen, traps = check(isle)
    if "--map" in sys.argv:
        map_picture(isle, seen - traps, sys.argv[sys.argv.index("--map") + 1])
    extra = features(isle, seen - traps)
    count, states, extent = export(isle, traps, extra)
    print(f"{len(extra['reliquaries'])} reliquaries, {len(extra['beacons'])} beacons, {len(extra['spawns'])} monster posts, "
          + ", ".join(f"gate {k} {len(v['cells']) // 3} bars" for k, v in extra['gates'].items()))
    silhouette()
    print(f"{OUT.relative_to(ROOT)}: {count} blocks, {states} states, x {extent[0]}..{extent[1]}, "
          f"z {extent[2]}..{extent[3]}, top y {extent[4]}, {OUT.stat().st_size // 1024} KB; "
          f"{len(TARGETS)} places walkable there and back ({len(seen) - len(traps)} spots, {len(traps)} traps), "
          f"{len(isle.w.chains)} great chains")


if __name__ == "__main__":
    main()
