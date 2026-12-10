"""The sewers' own pieces (docs/capital-plan.md, "Sewers: bygget"): the sewer lantern (a caged oil lamp hung on a short
chain from the vault, or on a wall bracket), the sluice gate across the channel (its posts, the gate of strapped planks
in its grooves, the spindle that lifts it), the sluice wheel on its geared pedestal, the street grate seen from below in
its stone frame, the light falling down a grate's shaft (dust motes in a pale beam), rats, slime and drips hanging from
the vault, and the tosher's gear (his riddle on a trestle, his poles and hooks, the day's finds).

Everything faces north (front to z = 0, its back against a wall at z = 16). Damp and grimy, never gory: wet brick,
black iron, rotten oak, slime, the warm light of an oil flame."""
from castle_furniture_arcane import _tex
from castle_furniture_hall import flat, mirror

NS, WE, UD = ("north", "south"), ("west", "east"), ("up", "down")


def _glass(seed):
    """Grimed amber panes with the flame behind them: bright in the middle, dirty at the edges."""
    def f(x, y, r):
        d = abs(x - 7.5) + abs(y - 8.5)
        c = (255, 220, 140) if d < 4 else (240, 184, 96) if d < 8 else (176, 126, 62)
        return tuple(v - 40 for v in c) if r.random() < 0.08 else c
    return _tex(f, seed, 4)


def _beam(seed):
    """The light down a grate's shaft: faint pale streaks and motes, the rest clear (cut out)."""
    def f(x, y, r):
        if x in (3, 12) and r.random() < 0.22:
            return (255, 240, 200)
        if r.random() < 0.035:
            return (255, 252, 236)
        return None
    return _tex(f, seed, 3)


def _slime(seed):
    """Wet black-green slime, a glint here and there."""
    def f(x, y, r):
        if r.random() < 0.08:
            return (150, 176, 120)
        return (44, 62, 34) if (x + y * 3) % 5 else (66, 88, 46)
    return _tex(f, seed, 5)


def _rot(seed):
    """Sodden oak gone black at the grain."""
    def f(x, y, r):
        return (58, 44, 30) if y % 5 == 4 else (86, 68, 46) if (x * 3 + y) % 7 else (72, 56, 38)
    return _tex(f, seed, 5)


def _rust(seed):
    def f(x, y, r):
        return (112, 58, 32) if r.random() < 0.3 else (70, 64, 60) if r.random() < 0.7 else (52, 48, 46)
    return _tex(f, seed, 4)


def _muck(seed):
    def f(x, y, r):
        return (62, 52, 36) if r.random() < 0.6 else (84, 70, 46) if r.random() < 0.7 else (46, 40, 30)
    return _tex(f, seed, 5)


def _textures():
    return {"sew_glass": _glass(2901), "sew_beam": _beam(2902), "sew_slime": _slime(2903), "sew_rot": _rot(2904), "sew_rust": _rust(2905),
            "sew_muck": _muck(2906),
            "sew_water": _tex(lambda x, y, r: (150, 190, 214) if (x + y) % 3 else (206, 230, 240), 2907, 6),
            "sew_stone": _tex(lambda x, y, r: (96, 96, 90) if x in (0, 15) or y in (0, 15) else (126, 124, 116) if (x * 5 + y * 3) % 9 else (110, 108, 100), 2908, 5)}


def register(F):
    F.mats.update(_textures())
    B = F.box
    IR, BLK, SOOT, OAK, ROT, RUST, SLIME, GLASS = "iron", "black_steel", "soot", "oak", "sew_rot", "sew_rust", "sew_slime", "sew_glass"
    RAT, ROPE, WAX, STONE = "slum_rat", "keep_rope", "wax", "sew_stone"

    def block(bid, name, parts, **kw):
        F.block("castle_sewers_" + bid, name, [flat(p) for p in parts], **kw)

    def flame(x, y, z, w=1.6, h=2.2):
        return F.cross((x, y, z), w, h)

    # ---- the sewer lantern: a square iron cage with grimed amber panes round an oil lamp, a ring on top
    def cage(y0, z0=4.5):
        x0, x1, z1 = 4.8, 11.2, z0 + 6.4
        els = [B((x0 - 0.4, y0, z0 - 0.4), (x1 + 0.4, y0 + 1.0, z1 + 0.4), BLK),                                   # the drip pan
               B((x0, y0 + 7.2, z0), (x1, y0 + 8.0, z1), BLK), B((x0 + 1.0, y0 + 8.0, z0 + 1.0), (x1 - 1.0, y0 + 9.0, z1 - 1.0), BLK),
               B((7.2, y0 + 9.0, (z0 + z1) / 2 - 0.8), (8.8, y0 + 9.6, (z0 + z1) / 2 + 0.8), RUST)]
        for px, pz in ((x0, z0), (x1 - 0.8, z0), (x0, z1 - 0.8), (x1 - 0.8, z1 - 0.8)):
            els.append(B((px, y0 + 1.0, pz), (px + 0.8, y0 + 7.2, pz + 0.8), BLK))
        for t in (2.6, 4.6):                                                                                        # bars across the panes
            els += [B((x0 - 0.1, y0 + t * 1.2, z0 - 0.1), (x1 + 0.1, y0 + t * 1.2 + 0.5, z0 + 0.3), BLK, faces=("north", "up", "down")),
                    B((x0 - 0.1, y0 + t * 1.2, z1 - 0.3), (x1 + 0.1, y0 + t * 1.2 + 0.5, z1 + 0.1), BLK, faces=("south", "up", "down"))]
        els += [B((x0 + 0.3, y0 + 1.0, z0 + 0.3), (x1 - 0.3, y0 + 7.2, z1 - 0.3), GLASS, shade=False, faces=NS + WE),
                B((7.0, y0 + 1.0, (z0 + z1) / 2 - 1.0), (9.0, y0 + 2.2, (z0 + z1) / 2 + 1.0), "keep_bronze"), *flame(8.0, y0 + 2.2, (z0 + z1) / 2, 1.8, 2.6)]
        return els
    chain = []
    for i, y in enumerate((10.2, 12.0, 13.8)):
        chain += [B((7.4, y, 7.4), (8.6, y + 1.4, 8.6), BLK) if i % 2 else B((7.0, y, 7.6), (9.0, y + 1.4, 8.4), BLK)]
    hung = cage(1.0, 4.8) + chain + [B((6.0, 15.4, 6.0), (10.0, 16.0, 10.0), RUST)]
    bracket = cage(2.0, 3.0) + [B((7.4, 12.4, 6.2), (8.6, 13.4, 16.0), BLK), B((6.6, 9.0, 15.0), (9.4, 15.0, 16.0), BLK),
                                B((7.6, 9.8, 11.4), (8.4, 13.0, 12.2), BLK, rot=("x", -45, (8, 11.4, 13.6))), B((7.5, 11.4, 6.6), (8.5, 12.4, 7.4), RUST)]
    block("lantern", "Sewer Lantern", [hung, bracket], shape=(4, 0, 4, 12, 16, 12), light=15, collide=False)

    # ---- the sluice gate: set in the channel's slot (its foot down in the water below); 0 west post, 1 the gate's middle, 2 east post
    def planks(x0, x1):
        out = []
        for k, y in enumerate((-14.0, -10.0, -6.0, -2.0, 2.0)):
            out.append(B((x0, y, 6.6), (x1, y + 3.8, 9.4), OAK if k % 2 else ROT))
        out += [B((x0, -12.6, 6.3), (x1, -11.6, 6.6), RUST, faces=("north", "up", "down")), B((x0, 0.0, 6.3), (x1, 1.0, 6.6), RUST, faces=("north", "up", "down")),
                B((x0, -9.0, 6.4), (x1, -6.0, 6.6), SLIME, faces=("north",))]                                  # the slime line it rose from
        return out

    def post(x0):
        x1 = x0 + 3.2
        return [B((x0, -16, 5.4), (x1, 16, 10.6), OAK), B((x0 + 0.4, -16, 5.0), (x1 - 0.4, -6.0, 5.4), SLIME, faces=("north",)),
                B((x0 - 0.2, 12.0, 5.2), (x1 + 0.2, 13.4, 10.8), RUST), B((x0 - 0.2, -4.0, 5.2), (x1 + 0.2, -2.6, 10.8), RUST)]
    beam = [B((0, 13.4, 5.6), (16, 16.0, 10.4), OAK)]
    gate0 = post(0.0) + planks(3.2, 16) + beam
    gate1 = planks(0, 16) + beam + [B((6.8, 3.0, 9.4), (9.2, 6.0, 10.4), RUST), B((7.4, 6.0, 7.4), (8.6, 24.0, 8.6), BLK),        # the lifting eye, the spindle
                                    B((5.6, 16.0, 6.0), (10.4, 18.0, 10.0), BLK), B((6.4, 18.0, 6.8), (9.6, 19.0, 9.2), RUST)]       # its nut on the beam
    block("sluice_gate", "Sluice Gate", [gate0, gate1, mirror(gate0)], shape=(0, 0, 5, 16, 16, 11))

    # ---- the sluice wheel: a squat geared pedestal on the walkway, the spindle's crown wheel, the big spoked hand wheel
    import math
    wheel = [B((3.0, 0, 4.0), (13.0, 1.2, 12.0), STONE), B((4.2, 1.2, 5.2), (11.8, 7.4, 10.8), BLK), B((3.8, 7.4, 4.8), (12.2, 8.4, 11.2), RUST),
             B((5.6, 2.6, 4.8), (10.4, 6.0, 5.2), RUST, faces=("north",)), B((7.2, 8.4, 7.2), (8.8, 13.2, 8.8), BLK)]
    for k in range(8):                                                                                              # the crown gear's teeth
        a = k * math.pi / 4
        x, z = 8 + math.cos(a) * 3.2, 8 + math.sin(a) * 3.2
        wheel.append(B((x - 0.6, 8.4, z - 0.6), (x + 0.6, 9.2, z + 0.6), BLK))
    cy, rr = 11.4, 4.3
    wheel += [B((7.0, cy - 1.0, 3.0), (9.0, cy + 1.0, 8.0), BLK)]                                                   # the axle out to the north
    for k in range(16):                                                                                             # the rim, in short bars
        a = k * math.pi / 8
        x, y = 8 + math.cos(a) * rr, cy + math.sin(a) * rr
        wheel.append(B((x - 0.85, y - 0.85, 2.0), (x + 0.85, y + 0.85, 3.2), BLK))
    for k in range(6):                                                                                              # six spokes, in steps out from the boss
        a = k * math.pi / 3
        for t in (1.6, 2.6, 3.5):
            x, y = 8 + math.cos(a) * t, cy + math.sin(a) * t
            wheel.append(B((x - 0.45, y - 0.45, 2.2), (x + 0.45, y + 0.45, 3.0), RUST))
    wheel += [B((6.8, cy - 1.2, 1.8), (9.2, cy + 1.2, 3.4), RUST), B((12.0, cy + 2.4, 0.4), (13.2, cy + 4.0, 2.2), OAK)]   # the boss, the handle on the rim
    block("sluice_wheel", "Sluice Wheel", [wheel], shape=(3, 0, 2, 13, 16, 12))

    # ---- the street grate: iron bars in a stone frame, the street's own level at its top; seen from the shaft below
    grate = [B((0, 0, 0), (16, 16, 2), STONE, faces=("north", "south", "up", "down")), B((0, 0, 14), (16, 16, 16), STONE, faces=("north", "south", "up", "down")),
             B((0, 0, 2), (2, 16, 14), STONE, faces=("west", "east", "up", "down")), B((14, 0, 2), (16, 16, 14), STONE, faces=("west", "east", "up", "down"))]
    for x in (3.0, 5.6, 8.2, 10.8):
        grate.append(B((x, 12.4, 2), (x + 1.4, 16.0, 14), BLK))
    grate += [B((2, 12.8, 7.2), (14, 15.2, 8.8), RUST)]
    block("street_grate", "Street Grate", [grate], shape=(0, 12, 0, 16, 16, 16))

    # ---- the light down a grate's shaft: a pale beam of dust and motes, crossed planes, unshaded
    beam_els = [*F.cross((8, 0, 8), 13, 16, "sew_beam")]
    beam_els += [B((2, 0, 8), (14, 16, 8.01), "sew_beam", shade=False, faces=NS), B((8, 0, 2), (8.01, 16, 14), "sew_beam", shade=False, faces=WE)]
    block("grate_light", "Grate Light", [beam_els], shape=(2, 0, 2, 14, 16, 14), light=10, collide=False)

    # ---- rats: a body, a tapered head with pink ears and nose, four feet, a long bare tail in segments
    def rat(x, z, yaw, k=1.0, up=False):
        """A rat at (x, z) looking north (yaw 0) or turned by 22.5 * yaw degrees about its middle."""
        rot = ("y", 22.5 * yaw, (x, 1, z)) if yaw else None
        s = lambda a, b, m, f=None: B((x + a[0] * k, a[1] * k, z + a[2] * k), (x + b[0] * k, b[1] * k, z + b[2] * k), m, rot=rot) if f is None \
            else B((x + a[0] * k, a[1] * k, z + a[2] * k), (x + b[0] * k, b[1] * k, z + b[2] * k), m, rot=rot, faces=f)
        if up:   # sat up on its haunches, sniffing
            els = [s((-1.4, 0.4, -0.6), (1.4, 4.4, 2.0), RAT), s((-1.0, 4.4, -1.6), (1.0, 6.2, 0.6), RAT), s((-0.5, 4.8, -2.6), (0.5, 5.8, -1.6), RAT),
                   s((-0.3, 5.0, -2.9), (0.3, 5.5, -2.6), "slum_pig"), s((-1.2, 6.0, -0.6), (-0.4, 7.0, 0.0), "slum_pig"), s((0.4, 6.0, -0.6), (1.2, 7.0, 0.0), "slum_pig"),
                   s((-0.9, 5.4, -1.65), (-0.5, 5.8, -1.55), SOOT, ("north",)), s((0.5, 5.4, -1.65), (0.9, 5.8, -1.55), SOOT, ("north",)),
                   s((-0.9, 2.6, -1.2), (0.9, 3.4, -0.6), "slum_pig"), s((-1.4, 0, -0.4), (-0.4, 0.5, 1.4), "slum_pig"), s((0.4, 0, -0.4), (1.4, 0.5, 1.4), "slum_pig"),
                   s((-0.3, 0, 2.0), (0.3, 0.5, 5.2), "slum_pig"), s((0.0, 0, 5.0), (0.6, 0.5, 7.4), "slum_pig")]
            return els
        els = [s((-1.5, 0.6, -2.2), (1.5, 3.2, 3.2), RAT), s((-1.1, 1.0, -4.0), (1.1, 2.8, -2.2), RAT), s((-0.6, 1.2, -5.0), (0.6, 2.2, -4.0), RAT),
               s((-0.3, 1.4, -5.3), (0.3, 1.9, -5.0), "slum_pig"), s((-1.3, 2.6, -3.2), (-0.5, 3.6, -2.6), "slum_pig"), s((0.5, 2.6, -3.2), (1.3, 3.6, -2.6), "slum_pig"),
               s((-0.9, 2.0, -4.05), (-0.5, 2.4, -3.95), SOOT, ("north",)), s((0.5, 2.0, -4.05), (0.9, 2.4, -3.95), SOOT, ("north",)),
               s((-1.4, 0, -1.8), (-0.6, 0.6, -0.8), "slum_pig"), s((0.6, 0, -1.8), (1.4, 0.6, -0.8), "slum_pig"),
               s((-1.4, 0, 1.6), (-0.6, 0.6, 2.6), "slum_pig"), s((0.6, 0, 1.6), (1.4, 0.6, 2.6), "slum_pig"),
               s((-0.3, 0.6, 3.2), (0.3, 1.1, 6.2), "slum_pig"), s((0.1, 0.2, 6.0), (0.7, 0.7, 8.6), "slum_pig"), s((0.5, 0, 8.4), (1.1, 0.5, 10.2), "slum_pig")]
        return els
    crust = [B((5.0, 0, 6.4), (9.6, 1.6, 9.0), "food", rot=("y", 22.5, (7, 0, 7.6))), B((5.6, 1.6, 6.8), (9.0, 1.9, 8.6), "slum_ash", faces=("up",))]
    rags = [B((1.0, 0, 3.0), (14.0, 2.4, 14.0), "slum_rag_grey"), B((3.0, 2.4, 5.0), (11.0, 3.6, 12.0), "slum_rag_brown"), B((9.0, 0, 1.0), (15.0, 1.6, 6.0), "slum_sacking"),
            B((2.0, 2.4, 9.0), (6.0, 3.0, 13.0), "slum_rag_cream", rot=("y", 22.5, (4, 2.6, 11)))]
    block("rat", "Sewer Rats", [rat(8.0, 9.0, 1), rat(4.6, 9.0, 2, 0.9) + rat(11.6, 6.4, -2, 0.85) + crust, rat(6.0, 8.0, 0, 1.0, True) + rat(11.4, 9.6, -2, 0.8),
                                rags + rat(6.0, 9.4, 1, 0.85) + [B((8.4, 2.8, 4.0), (11.6, 5.8, 8.6), RAT, rot=("y", -22.5, (10, 4, 6)))]],
          shape=(2, 0, 2, 14, 5, 14), collide=False)

    # ---- slime and drips hung from the vault: strands of black-green slime, a bead of water at the end of the longest
    def strand(x, z, top, bot, w=0.9):
        return [B((x - w / 2, bot, z - w / 2), (x + w / 2, top, z + w / 2), SLIME), B((x - w / 2 - 0.3, top - 1.6, z - w / 2 - 0.3), (x + w / 2 + 0.3, top, z + w / 2 + 0.3), SLIME)]
    drip0 = [B((3.0, 15.4, 3.6), (8.0, 16.0, 7.0), SLIME), B((6.4, 15.4, 8.4), (12.4, 16.0, 13.2), SLIME), B((9.6, 15.5, 4.2), (12.6, 16.0, 7.6), SLIME)]
    for x, z, b in ((4.0, 5.0, 10.6), (7.2, 9.6, 8.0), (11.0, 6.0, 11.8), (9.4, 12.0, 12.6), (5.2, 11.4, 12.2)):
        drip0 += strand(x, z, 16.0, b)
    drip0 += [B((6.8, 6.6, 9.2), (7.6, 7.6, 10.0), "sew_water", shade=False)]
    drip1 = [B((3.6, 15.4, 4.4), (7.2, 16.0, 7.8), SLIME), B((8.6, 15.4, 7.4), (12.6, 16.0, 10.4), SLIME), B((5.0, 15.5, 9.6), (9.0, 16.0, 12.6), SLIME)]
    for x, z, b in ((5.0, 6.0, 4.6), (10.6, 9.0, 6.4), (8.0, 4.0, 11.0), (6.0, 11.0, 9.4)):
        drip1 += strand(x, z, 16.0, b, 1.0)
    drip1 += [B((4.6, 3.4, 5.6), (5.4, 4.4, 6.4), "sew_water", shade=False), B((10.2, 5.2, 8.6), (11.0, 6.2, 9.4), "sew_water", shade=False)]
    block("drip", "Slime and Drips", [drip0, drip1], shape=(2, 3, 2, 14, 16, 14), collide=False)

    # ---- the tosher's gear: 0 his riddle on a trestle over a bucket, 1 his poles and hooks against the wall, 2 the day's finds
    tr = [B((1.0, 0, 3.0), (2.0, 9.0, 4.0), ROT, rot=("z", 22.5, (1.5, 0, 3.5))), B((14.0, 0, 3.0), (15.0, 9.0, 4.0), ROT, rot=("z", -22.5, (14.5, 0, 3.5))),
          B((1.0, 0, 12.0), (2.0, 9.0, 13.0), ROT, rot=("z", 22.5, (1.5, 0, 12.5))), B((14.0, 0, 12.0), (15.0, 9.0, 13.0), ROT, rot=("z", -22.5, (14.5, 0, 12.5))),
          B((0.6, 8.0, 3.0), (15.4, 9.0, 4.0), ROT), B((0.6, 8.0, 12.0), (15.4, 9.0, 13.0), ROT)]
    riddle = [B((2.6, 9.0, 3.6), (13.4, 11.4, 4.4), OAK), B((2.6, 9.0, 11.6), (13.4, 11.4, 12.4), OAK), B((2.6, 9.0, 4.4), (3.4, 11.4, 11.6), OAK),
              B((12.6, 9.0, 4.4), (13.4, 11.4, 11.6), OAK), B((3.4, 9.4, 4.4), (12.6, 9.6, 11.6), BLK, faces=UD), B((4.6, 9.6, 5.6), (9.6, 10.6, 9.4), "sew_muck"),
              B((9.8, 9.6, 6.0), (10.6, 9.9, 6.8), "gold"), B((6.0, 10.6, 7.0), (6.8, 10.9, 7.8), "gold")]
    bucket = [B((5.0, 0, 5.6), (11.0, 5.0, 11.0), ROT), B((5.4, 4.0, 6.0), (10.6, 4.4, 10.6), "sew_muck", faces=("up",)), B((4.8, 1.0, 5.4), (11.2, 1.6, 11.2), RUST),
              B((4.8, 3.6, 5.4), (11.2, 4.2, 11.2), RUST)]
    poles = [B((2.0, 0, 13.4), (3.0, 16.0, 14.4), OAK, rot=("z", -22.5, (2.5, 0, 14))), B((1.0, 13.0, 13.2), (5.4, 13.8, 14.6), BLK, rot=("z", -22.5, (2.5, 0, 14))),
             B((6.0, 0, 14.0), (7.0, 16.0, 15.0), ROT), B((5.0, 14.4, 13.8), (8.0, 15.2, 15.2), BLK), B((4.6, 12.6, 14.0), (5.4, 15.2, 15.0), BLK),
             B((10.2, 0, 13.6), (11.2, 15.0, 14.6), OAK, rot=("z", 22.5, (10.7, 0, 14.1))), B((8.0, 14.0, 13.2), (14.4, 15.0, 14.8), BLK, rot=("z", 22.5, (10.7, 0, 14.1))),
             B((8.6, 12.6, 13.0), (9.4, 14.0, 15.0), BLK, rot=("z", 22.5, (10.7, 0, 14.1))), B((12.4, 12.6, 13.0), (13.2, 14.0, 15.0), BLK, rot=("z", 22.5, (10.7, 0, 14.1))),
             B((12.6, 0, 9.0), (15.4, 5.0, 12.0), "slum_sacking"), B((12.9, 5.0, 9.4), (15.1, 6.0, 11.6), ROPE)]
    finds = [B((2.0, 0, 4.0), (10.0, 4.0, 12.0), "tem_basket"), B((2.6, 4.0, 4.6), (9.4, 4.6, 11.4), "sew_muck", faces=("up",)),
             B((3.4, 4.6, 6.0), (5.2, 5.4, 7.8), "gold"), B((6.0, 4.6, 5.4), (7.2, 5.2, 6.6), "gold"), B((4.8, 4.6, 8.4), (8.4, 5.4, 9.2), IR),
             B((10.6, 0, 7.0), (14.0, 3.6, 10.4), "cata_clay"), B((11.2, 3.6, 7.6), (13.4, 4.4, 9.8), "cata_clay"), B((11.8, 4.4, 8.2), (12.8, 4.8, 9.2), SOOT),
             B((9.0, 0, 11.6), (15.0, 0.8, 12.6), "cata_bone_old", rot=("y", 22.5, (12, 0, 12))), B((4.0, 0, 12.6), (6.6, 1.4, 14.6), RUST),
             B((10.4, 0, 2.6), (12.0, 0.4, 4.2), "gold"), B((12.4, 0, 3.0), (13.6, 0.3, 4.2), "gold")]
    block("tosher_gear", "Tosher's Gear", [tr + riddle + bucket, poles, finds], shape=(1, 0, 2, 15, 12, 15), collide=False)
