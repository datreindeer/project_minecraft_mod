"""The Capital's wall blocks (capital/CapitalBlocks.java): blockstates, models, item models, lang, loot and tags.
Textures: draw_capital_blocks.py (run first). Stairs and slabs are the game's own files renamed (needs the patched jar
in build/). Then gen_heightmap.py.

  rampart_ashlar        512 states px, py, pz (0..7): its position in an 8 x 8 x 8 pattern; each side shows that
                        part of the 128 x 128 ashlar picture, the top that part of the flagstones (connected textures)
  rampart_ashlar_weathered, _mossy   the same, grimy and mossy: the lower wall and its foot
  capital_brazier       a wrought-iron fire bowl on four legs, glowing coals and flames rising past the block
  capital_pennant       a swallow-tailed blue and gold pennant, set one block east of a pole's top
  capital_banner        facing, large: a great hanging banner of the Capital Emblem; only its rod's block, the cloth
                        and rod drawn by client/CapitalBannerRenderer (empty model), a flat icon as its item
  rampart_merlon        facing, pos/neg (a merlon beside it along the wall), top (none above): one long cap stone over
                        joined merlons, overhanging only at the free ends; quoin margins only on free ends
  rampart_arrow_loop    facing, part (single, bottom, middle, top): loops stacked into one tall slit, round ends at the
                        bottom and top, a cross slit in the middle, open right through and splayed inside
  rampart_window        facing, part: the same joining, a round-headed light six texels wide with a sill
  rampart_window_lit    the window with leaded glass glowing from within (emissive): a lit room at night
  capital_sconce        facing: a fire basket on an iron arm off the wall face
  capital_portcullis    axis, bottom: a course of oak and iron grille, spiked at the bottom; worked by the windlass
  capital_gate_winch    the windlass over a gate that lets the portcullis down at dusk and winds it up at dawn
  rampart_corbel        facing: stepped corbel under a lintel, carrying a parapet one block out
  rampart_coping (+ slab, stairs), royal_slate (+ slab, stairs)
  noble_ashlar          the same 512 states: the nobles' finely coursed pale limestone (its top the same picture)
  noble_dressed (+ slab, stairs)   dressed blocks of that stone: quoins, lintels, sills, cornices
  royal_ashlar          the same 512 states: the castle's blackened stone
  royal_leaded_pane     a pane of clear glass in small leaded lozenges (the game's pane shapes, translucent)
  royal_dressed (+ slab, stairs, wall), royal_gilded   dressed blocks of it, and one with a gilded fillet (string courses)
  arcane_ashlar, arcane_dressed (+ slab, stairs, wall), arcane_silvered, arcane_tile (+ slab, stairs),
  arcane_leaded_pane    the Magic Guild's pale stone, silver and violet: the royal family's siblings, made the same way
  arcane_crystal        a plain cube of glowing violet crystal
  martial_rubble (512 states, like the ashlar), martial_dressed (+ slab, stairs, wall), martial_banded, martial_iron,
  martial_tile (+ slab, stairs), martial_leaded_pane   the Melee Guild's rough grey rubble, cut stone, iron and
                        red-brown tiles: the same family again
  cathedral_ashlar (512 states), cathedral_dressed (+ slab, stairs, wall), cathedral_banded, cathedral_dark (+ slab,
                        stairs), cathedral_slate (+ slab, stairs)   the Cathedral's ivory limestone, black stone and slates
  cathedral_tracery     axis, part (0..7): a thin plane of stone bars over glass; cathedral_glass_crimson/_ivory/_amber,
                        cathedral_louvre, cathedral_railing: the same plane (axis); cathedral_door: part 0 boards, 1 a strap hinge
  cathedral_pier, cathedral_floor   kind (0..2): base, shafts, capital; ivory, black, crimson tiles
  cathedral_carpet (facing, kind 0 field, 1 a border on the facing side, 2 on it and the side to its left, 3 on it and the far side),
  cathedral_inlay (facing, kind 0 band, 1 diagonal ray, 2 ray pointing to facing, 3 lozenge): the crimson runner and the crossing's marbles
  cathedral_paving (kind 0 ivory flags, 1 black, 2 worn), cathedral_gravel, cathedral_earth (PathBlock: fringes over the soil beside them): the close's paving, walks and bare earth
  cathedral_rib, _boss, _sigil (cubes), cathedral_pinnacle (kind 0 foot, 1 spirelet), cathedral_gargoyle (facing), cathedral_finial
  temple_stone, temple_stone_mossy (512 states), temple_dressed (+ slab, stairs, wall), temple_paving (kind 0 flags, 1 mossy,
                        2 worn), temple_gravel, temple_earth (PathBlock), temple_roof (+ slab, stairs), temple_bronze, temple_sigil,
                        temple_timber (axis), temple_planks (+ slab), temple_lattice (a plane): the Temple's grey-green stone,
                        verdigris bronze and dark timber
  temple_post, temple_column, temple_monolith   kind 0 foot, 1 shaft, 2 head: a carved timber post, a stone column, a standing stone
  temple_bracket (facing: the post behind it), temple_channel (north, east, south, west: the rill runs out that side),
  temple_stepping_stone (waterlogged)
  library_ashlar, library_brick (512 states), library_dressed (+ slab, stairs, wall), library_string, library_cornice,
                        library_sigil (kind 0..2: the open book's three blocks), library_slate (+ slab, stairs), library_copper (+ slab),
                        library_leaded (a plane; part 0 plain, 1 amber quarries, 2 a roundel), library_pier, library_column (kind 0..2),
                        library_paving (kind 0 flags, 1 worn, 2 dark inset), library_parquet, library_gravel (PathBlock), library_beam (axis),
                        library_planks (+ slab, stairs), library_panel, library_balustrade (a plane), library_finial: the Library's honey
                        stone, red-brown brick, grey-green slate, dark oak and clear leaded glass
  library_arch, library_window_head   facing (the jamb's side), kind 0 crown, 1 shoulder, 2 haunch of a five-wide round arch, 3 haunch,
                        4 shoulder, 5 crown of a three-wide one; the window head holds leaded glass under its curve
  library_rake (facing: its low side), library_weathering (its high side), library_bracket (away from its post)
  library_shelf         facing, kind 0 two shelves, 1 a shelf over the plinth, 2 a shelf under the cornice, 3 both: a bookcase, each
                        drawn at random from three pictures of books
  library_armillary     kind 0 a stem, 1 brass rings
  capital_paving_fan/_cobble/_flag (+ _worn, _mossy)   64 states px, pz: the street paving, connected like the ashlar
                        (textures from draw_capital_paving.py)
  capital_paving_fan/_worn/_mossy_slab   type, px, pz: fan sett slabs for the main streets' ramps
  capital_paving_cobble/_worn/_mossy_slab   the same in cobbles: the bridges' humps and slopes on ordinary streets

Run: python scripts/gen_capital_blocks.py
"""
import json
import math
import re
import zipfile
from pathlib import Path
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
S = "mechanical:"
T = "mechanical:block/capital/"
TURN_Y = {"north": 0, "east": 90, "south": 180, "west": 270}  # models are made facing north (outer face at z = 0)
FACES = ("down", "up", "north", "south", "east", "west")

NAMES = {
    "rampart_ashlar": "Rampart Ashlar", "rampart_ashlar_weathered": "Weathered Rampart Ashlar", "rampart_ashlar_mossy": "Mossy Rampart Ashlar", "capital_brazier": "Capital Brazier", "capital_pennant": "Capital Pennant", "capital_banner": "Capital Banner", "rampart_coping": "Rampart Coping", "rampart_coping_slab": "Rampart Coping Slab",
    "rampart_coping_stairs": "Rampart Coping Stairs", "rampart_merlon": "Rampart Merlon",
    "rampart_arrow_loop": "Rampart Arrow Loop", "rampart_window": "Rampart Window", "rampart_window_lit": "Lit Rampart Window", "capital_sconce": "Capital Sconce", "capital_portcullis": "Capital Portcullis", "capital_gate_winch": "Gate Windlass", "rampart_corbel": "Rampart Corbel", "royal_slate": "Royal Slate",
    "royal_slate_slab": "Royal Slate Slab", "royal_slate_stairs": "Royal Slate Stairs",
    "capital_paving_fan": "Fan Setts", "capital_paving_fan_worn": "Worn Fan Setts", "capital_paving_fan_mossy": "Mossy Fan Setts",
    "capital_paving_cobble": "Capital Cobbles", "capital_paving_cobble_worn": "Worn Capital Cobbles", "capital_paving_cobble_mossy": "Mossy Capital Cobbles",
    "capital_paving_flag": "Capital Flagstones", "capital_paving_flag_worn": "Worn Capital Flagstones", "capital_paving_flag_mossy": "Mossy Capital Flagstones",
    "noble_ashlar": "Noble Ashlar", "noble_dressed": "Noble Dressed Stone", "noble_dressed_slab": "Noble Dressed Stone Slab",
    "noble_dressed_stairs": "Noble Dressed Stone Stairs",
    "royal_ashlar": "Royal Ashlar", "royal_dressed": "Royal Dressed Stone", "royal_dressed_slab": "Royal Dressed Stone Slab",
    "royal_dressed_stairs": "Royal Dressed Stone Stairs", "royal_dressed_wall": "Royal Dressed Stone Wall", "royal_gilded": "Gilded Royal Stone",
    "royal_leaded_pane": "Royal Leaded Glass Pane",
    "arcane_ashlar": "Arcane Ashlar", "arcane_dressed": "Arcane Dressed Stone", "arcane_dressed_slab": "Arcane Dressed Stone Slab",
    "arcane_dressed_stairs": "Arcane Dressed Stone Stairs", "arcane_dressed_wall": "Arcane Dressed Stone Wall", "arcane_silvered": "Silvered Arcane Stone",
    "arcane_leaded_pane": "Arcane Leaded Glass Pane", "arcane_tile": "Arcane Roof Tiles", "arcane_tile_slab": "Arcane Roof Tile Slab",
    "arcane_tile_stairs": "Arcane Roof Tile Stairs", "arcane_crystal": "Arcane Crystal",
    "martial_rubble": "Martial Rubble", "martial_dressed": "Martial Dressed Stone", "martial_dressed_slab": "Martial Dressed Stone Slab",
    "martial_dressed_stairs": "Martial Dressed Stone Stairs", "martial_dressed_wall": "Martial Dressed Stone Wall", "martial_banded": "Iron-Banded Martial Stone",
    "martial_iron": "Martial Iron Plate", "martial_panel": "Martial Oak Panelling", "martial_leaded_pane": "Martial Grilled Glass Pane", "martial_tile": "Martial Roof Tiles",
    "martial_tile_slab": "Martial Roof Tile Slab", "martial_tile_stairs": "Martial Roof Tile Stairs",
    "moonwood": "Moonwood", "moonleaf": "Moonleaf", "moonleaf_bloom": "Moonleaf Blossom",
    "cathedral_ashlar": "Cathedral Ashlar", "cathedral_dressed": "Cathedral Dressed Stone", "cathedral_dressed_slab": "Cathedral Dressed Stone Slab",
    "cathedral_dressed_stairs": "Cathedral Dressed Stone Stairs", "cathedral_dressed_wall": "Cathedral Colonnette", "cathedral_banded": "Cathedral String Course",
    "cathedral_dark": "Cathedral Blackstone", "cathedral_dark_slab": "Cathedral Blackstone Slab", "cathedral_dark_stairs": "Cathedral Blackstone Stairs",
    "cathedral_slate": "Cathedral Slate", "cathedral_slate_slab": "Cathedral Slate Slab", "cathedral_slate_stairs": "Cathedral Slate Stairs",
    "cathedral_tracery": "Cathedral Tracery", "cathedral_glass_crimson": "Crimson Cathedral Glass", "cathedral_glass_ivory": "Ivory Cathedral Glass",
    "cathedral_glass_amber": "Amber Cathedral Glass", "cathedral_louvre": "Cathedral Louvre", "cathedral_railing": "Cathedral Ridge Cresting", "cathedral_door": "Cathedral Door", "cathedral_arch": "Cathedral Arch Stone", "cathedral_weathering": "Cathedral Weathering",
    "cathedral_carpet": "Cathedral Carpet", "cathedral_inlay": "Cathedral Floor Inlay",
    "cathedral_pier": "Cathedral Pier", "cathedral_floor": "Cathedral Floor Tiles", "cathedral_paving": "Cathedral Paving", "cathedral_gravel": "Cathedral Gravel", "cathedral_earth": "Trodden Churchyard Earth", "cathedral_rib": "Cathedral Vault Rib", "cathedral_boss": "Cathedral Vault Boss",
    "cathedral_pinnacle": "Cathedral Pinnacle", "cathedral_gargoyle": "Cathedral Gargoyle", "cathedral_finial": "Cathedral Finial", "cathedral_sigil": "Cathedral Sigil Stone",
    "temple_stone": "Temple Stone", "temple_stone_mossy": "Mossy Temple Stone", "temple_dressed": "Temple Dressed Stone", "temple_dressed_slab": "Temple Dressed Stone Slab",
    "temple_dressed_stairs": "Temple Dressed Stone Stairs", "temple_dressed_wall": "Temple Colonnette", "temple_paving": "Temple Paving", "temple_gravel": "Temple River Gravel",
    "temple_earth": "Trodden Grove Earth", "temple_litter": "Grove Leaf Litter", "temple_moss": "Temple Garden Moss", "temple_bark": "Old Oak Bark", "temple_bark_mossy": "Mossy Old Oak Bark", "temple_raked": "Raked Temple Gravel", "temple_roof": "Verdigris Temple Roofing", "temple_roof_slab": "Verdigris Temple Roofing Slab", "temple_roof_stairs": "Verdigris Temple Roofing Stairs",
    "temple_bronze": "Temple Bronze", "temple_sigil": "Temple Sigil Stone", "temple_timber": "Temple Timber", "temple_planks": "Temple Boards", "temple_planks_slab": "Temple Board Slab",
    "temple_post": "Temple Post", "temple_column": "Temple Column", "temple_bracket": "Temple Bracket", "temple_lattice": "Temple Lattice", "temple_channel": "Temple Rill",
    "temple_stepping_stone": "Temple Stepping Stone", "temple_monolith": "Temple Standing Stone",
    "library_ashlar": "Library Ashlar", "library_brick": "Library Brick", "library_dressed": "Library Dressed Stone", "library_dressed_slab": "Library Dressed Stone Slab",
    "library_dressed_stairs": "Library Dressed Stone Stairs", "library_dressed_wall": "Library Colonnette", "library_string": "Library String Course", "library_cornice": "Library Cornice",
    "library_sigil": "Library Sigil Stone", "library_slate": "Library Slate", "library_slate_slab": "Library Slate Slab", "library_slate_stairs": "Library Slate Stairs",
    "library_copper": "Library Roofing Copper", "library_copper_slab": "Library Roofing Copper Slab", "library_leaded": "Library Leaded Glass", "library_arch": "Library Arch Stone",
    "library_window_head": "Library Window Head", "library_rake": "Library Gable Coping", "library_weathering": "Library Weathering", "library_pier": "Library Pier", "library_plinth": "Library Plinth", "library_column": "Library Column",
    "library_finial": "Library Finial", "library_paving": "Library Paving", "library_parquet": "Library Parquet", "library_gravel": "Library Gravel", "library_beam": "Library Beam",
    "library_planks": "Library Boards", "library_planks_slab": "Library Board Slab", "library_planks_stairs": "Library Board Stairs", "library_panel": "Library Panelling",
    "library_bracket": "Library Bracket", "library_balustrade": "Library Balustrade", "library_shelf": "Library Bookcase", "library_armillary": "Library Armillary Sphere",
    "square_paving": "Great Square Paving", "square_ashlar": "Great Square Ashlar", "square_dressed": "Great Square Dressed Stone", "square_dressed_slab": "Great Square Dressed Stone Slab",
    "square_column": "Great Square Column", "square_arch": "Great Square Arch Stone",
    "market_stone": "Market Hall Sandstone", "market_dressed": "Market Hall Dressed Stone", "market_dressed_slab": "Market Hall Dressed Stone Slab",
    "market_dressed_stairs": "Market Hall Dressed Stone Stairs", "market_string": "Market Hall String Course", "market_column": "Market Hall Column",
    "market_arch": "Market Hall Arch Stone", "market_rake": "Market Hall Gable Coping", "market_finial": "Market Hall Finial", "market_shingle": "Oak Shingles",
    "market_shingle_slab": "Oak Shingle Slab", "market_shingle_stairs": "Oak Shingle Stairs", "market_beam": "Market Hall Beam", "market_planks": "Market Hall Boards",
    "market_planks_slab": "Market Hall Board Slab", "market_planks_stairs": "Market Hall Board Stairs", "market_plaster": "Lime Plaster", "market_louvre": "Oak Louvre",
    "market_bracket": "Market Hall Bracket",
    "eastmarket_shingle": "Russet Oak Shingles", "eastmarket_shingle_slab": "Russet Oak Shingle Slab", "eastmarket_shingle_stairs": "Russet Oak Shingle Stairs", "eastmarket_verge": "Russet Oak Verge",
    "bank_rustic": "Bank Rusticated Granite", "bank_stone": "Bank Granite Ashlar", "bank_dressed": "Bank Dressed Granite", "bank_dressed_slab": "Bank Dressed Granite Slab",
    "bank_dressed_stairs": "Bank Dressed Granite Stairs", "bank_cornice": "Bank Cornice", "bank_column": "Bank Fluted Column", "bank_arch": "Bank Arch Stone",
    "bank_rake": "Bank Pediment Coping", "bank_lead": "Roofing Lead", "bank_lead_slab": "Roofing Lead Slab", "bank_lead_slope": "Roofing Lead Slope",
    "order_stone": "Ironstone Ashlar", "order_dressed": "Buff Sandstone", "order_dressed_slab": "Buff Sandstone Slab", "order_dressed_stairs": "Buff Sandstone Stairs",
    "order_arch": "Order Hall Arch Stone", "order_frame": "Black-and-White Timber Frame", "order_beam": "Tarred Oak Beam", "order_plaster": "White Lime Plaster", "order_barge": "Tarred Bargeboard",
    "arena_travertine": "Arena Travertine", "arena_dressed": "Arena Limestone", "arena_dressed_slab": "Arena Limestone Slab", "arena_dressed_stairs": "Arena Limestone Stairs",
    "arena_sand": "Arena Sand", "arena_paving": "Arena Paving", "arena_curve": "Arena Curve Stone", "arena_curve_dressed": "Arena Curve Limestone", "arena_bench": "Arena Bench", "slum_boards": "Slum Boards",
    "arena_arch": "Arena Arch Stone",
    "order_floor": "Order Hall Floor", "order_planks": "Order Hall Boards", "order_planks_slab": "Order Hall Board Slab",
    "bank_marble": "Bank Marble", "bank_ceiling": "Bank Coffered Ceiling", "bank_panel": "Walnut Panelling", "bank_grille": "Bronze Window Grille", "bank_paving": "Bank Paving",
    "capital_paving_fan_slab": "Fan Sett Slab", "capital_paving_fan_worn_slab": "Worn Fan Sett Slab", "capital_paving_fan_mossy_slab": "Mossy Fan Sett Slab",
    "capital_paving_cobble_slab": "Capital Cobble Slab", "capital_paving_cobble_worn_slab": "Worn Capital Cobble Slab", "capital_paving_cobble_mossy_slab": "Mossy Capital Cobble Slab",
}
TEMPLE_WOOD = ("temple_bark", "temple_bark_mossy", "temple_timber", "temple_planks", "temple_planks_slab", "temple_post", "temple_bracket", "temple_lattice")
LIBRARY_WOOD = ("library_parquet", "library_beam", "library_planks", "library_planks_slab", "library_planks_stairs", "library_panel", "library_bracket", "library_balustrade", "library_shelf")
MARKET_WOOD = ("market_shingle", "market_shingle_slab", "market_shingle_stairs", "market_beam", "market_planks", "market_planks_slab", "market_planks_stairs", "market_louvre", "market_bracket", "eastmarket_shingle", "eastmarket_shingle_slab", "eastmarket_shingle_stairs", "eastmarket_verge")
BANK_WOOD = ("bank_ceiling", "bank_panel")
ORDER_WOOD = ("order_frame", "order_beam", "order_barge", "order_planks", "order_planks_slab", "arena_bench", "slum_boards")
PAVINGS = [f"capital_paving_{k}{v}" for k in ("fan", "cobble", "flag") for v in ("", "_worn", "_mossy")]


def write(path, obj):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def item(block, model):
    write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": S + "block/" + model}})


def face(tex, uv=None, cull=None):
    f = {"texture": "#" + tex}
    if uv is not None:
        f["uv"] = uv
    if cull:
        f["cullface"] = cull
    return f


def element(lo, hi, tex, faces=FACES, uvs=None):
    """A box; faces on the block's own sides cull against a full neighbour. uv is left to the game (taken from the
    box's place in the block) unless given in ``uvs``."""
    cull = {"down": lo[1] == 0, "up": hi[1] == 16, "north": lo[2] == 0, "south": hi[2] == 16, "west": lo[0] == 0, "east": hi[0] == 16}
    return {"from": list(lo), "to": list(hi),
            "faces": {f: face(tex, (uvs or {}).get(f), f if cull[f] else None) for f in faces}}


# ---------------------------------------------------------------- ashlar: connected by position

def ashlar(block="rampart_ashlar", top_tex="rampart_flagstones"):
    variants = {}
    for px in range(8):
        for py in range(8):
            for pz in range(8):
                row = (7 - py) * 2

                def side(col):
                    return [col * 2, row, col * 2 + 2, row + 2]
                top = [px * 2, pz * 2, px * 2 + 2, pz * 2 + 2]
                faces = {
                    "north": face("side", side((8 - px) % 8), "north"), "south": face("side", side(px), "south"),
                    "east": face("side", side((8 - pz) % 8), "east"), "west": face("side", side(pz), "west"),
                    "up": face("top", top, "up"), "down": face("top", top, "down"),
                }
                name = f"capital/{block}_{px}{py}{pz}"
                write(A / f"models/block/{name}.json", {
                    "parent": "minecraft:block/block",
                    "textures": {"side": T + block, "top": T + top_tex, "particle": T + block},
                    "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]})
                variants[f"px={px},py={py},pz={pz}"] = {"model": S + "block/" + name}
    write(A / f"blockstates/{block}.json", {"variants": variants})
    item(block, f"capital/{block}_000")


# ---------------------------------------------------------------- paving: connected by position across the ground

def paving(block):
    """64 states px, pz (0..7): the top shows that block's part of the 128 x 128 paving picture (draw_capital_paving.py);
    the sides the same picture, so a street's edge over a step reads as the stones' ends."""
    variants = {}
    for px in range(8):
        for pz in range(8):
            top = [px * 2, pz * 2, px * 2 + 2, pz * 2 + 2]
            faces = {f: face("all", top, f) for f in FACES}
            name = f"capital/{block}_{px}{pz}"
            write(A / f"models/block/{name}.json", {
                "parent": "minecraft:block/block",
                "textures": {"all": T + block, "particle": T + block},
                "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]})
            variants[f"px={px},pz={pz}"] = {"model": S + "block/" + name}
    write(A / f"blockstates/{block}.json", {"variants": variants})
    item(block, f"capital/{block}_00")


def paving_slab(base):
    """The paving's slab (bottom, top, double), px, pz like the paving: the main streets' ramps between terraces."""
    block, variants = base + "_slab", {}
    for px in range(8):
        for pz in range(8):
            top = [px * 2, pz * 2, px * 2 + 2, pz * 2 + 2]
            for half, (y0, y1) in (("bottom", (0, 8)), ("top", (8, 16))):
                side = [px * 2, pz * 2 + (0 if half == "top" else 1), px * 2 + 2, pz * 2 + (1 if half == "top" else 2)]
                faces = {f: face("all", top if f in ("up", "down") else side) for f in FACES}
                faces["down" if half == "bottom" else "up"]["cullface"] = "down" if half == "bottom" else "up"
                for f in ("north", "south", "east", "west"):
                    faces[f]["cullface"] = f
                name = f"capital/{block}_{half}_{px}{pz}"
                write(A / f"models/block/{name}.json", {
                    "parent": "minecraft:block/block",
                    "textures": {"all": T + base, "particle": T + base},
                    "elements": [{"from": [0, y0, 0], "to": [16, y1, 16], "faces": faces}]})
                variants[f"px={px},pz={pz},type={half}"] = {"model": S + "block/" + name}
            variants[f"px={px},pz={pz},type=double"] = {"model": S + f"block/capital/{base}_{px}{pz}"}
    write(A / f"blockstates/{block}.json", {"variants": variants})
    item(block, f"capital/{block}_bottom_00")


# ---------------------------------------------------------------- brazier: a big open fire in an iron bowl

def brazier():
    """Four splayed legs and a bowl of wrought iron with a rim, glowing coals heaped in it, and the campfire's flames as
    four crossed planes rising to near two blocks: a fire that reads from far off. Cutout for the flames."""
    iron, coal, fire = "iron", "coal", "fire"
    els = []
    for x, z in ((2, 2), (12, 2), (2, 12), (12, 12)):
        els.append(element((x, 0, z), (x + 2, 7, z + 2), iron))
    els.append(element((2, 6, 2), (14, 8, 14), iron))                    # the bowl's floor
    for lo, hi in (((1, 8, 1), (15, 12, 2.5)), ((1, 8, 13.5), (15, 12, 15)), ((1, 8, 2.5), (2.5, 12, 13.5)), ((13.5, 8, 2.5), (15, 12, 13.5))):
        els.append(element(lo, hi, iron))
    els.append(element((2.5, 8, 2.5), (13.5, 10.5, 13.5), coal, faces=("up", "north", "south", "east", "west")))
    for angle in (45, -45, 22.5, -22.5):
        els.append({"from": [0, 9, 8], "to": [16, 30, 8], "shade": False,
                    "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": angle, "rescale": True},
                    "faces": {"north": {"texture": "#" + fire, "uv": [0, 0, 16, 16]}, "south": {"texture": "#" + fire, "uv": [0, 0, 16, 16]}}})
    write(A / "models/block/capital/capital_brazier.json", {
        "parent": "minecraft:block/block", "ambientocclusion": False, "render_type": "minecraft:cutout",
        "textures": {"iron": "minecraft:block/anvil", "coal": "minecraft:block/magma", "fire": "minecraft:block/campfire_fire",
                     "particle": "minecraft:block/anvil"},
        "elements": els})
    write(A / "blockstates/capital_brazier.json", {"variants": {"": {"model": S + "block/capital/capital_brazier"}}})
    item("capital_brazier", "capital/capital_brazier")


# ---------------------------------------------------------------- pennant: flag cloth on its pole top

def pennant():
    """Placed one block east of the pole's top: the pole (x -8) runs on up through it to a gold finial, and a swallow-
    tailed blue pennant, 1.5 blocks deep at the pole, with a gold stripe streams 2.5 blocks east, thin and seen from both sides."""
    BLUE, GOLD = [0, 0, 8, 16], [8, 0, 16, 16]

    def box(lo, hi, tex, uv):
        return {"from": list(lo), "to": list(hi), "faces": {f: {"texture": "#" + tex, "uv": uv} for f in FACES}}
    els = [box((-9.5, 0, 6.5), (-6.5, 28, 9.5), "pole", [0, 0, 3, 16]),
           box((-10.5, 28, 5.5), (-5.5, 31.5, 10.5), "cloth", GOLD)]
    for x0, x1, y0, y1 in ((-6.5, 6, 3, 27), (6, 18, 6, 24), (18, 27, 9, 21), (27, 32, 9, 13.5), (27, 32, 16.5, 21)):
        els.append(box((x0, y0, 7.5), (x1, y1, 8.5), "cloth", BLUE))
    els.append(box((-6.5, 13.5, 7.4), (27, 16.5, 8.6), "cloth", GOLD))
    write(A / "models/block/capital/capital_pennant.json", {
        "parent": "minecraft:block/block", "ambientocclusion": False,
        "textures": {"pole": "minecraft:block/dark_oak_planks", "cloth": T + "capital_pennant", "particle": T + "capital_pennant"},
        "elements": els})
    # placed, only the pole stands as a model: the cloth waves, drawn by client/PennantRenderer
    write(A / "models/block/capital/capital_pennant_pole.json", {
        "parent": "minecraft:block/block", "ambientocclusion": False,
        "textures": {"pole": "minecraft:block/dark_oak_planks", "cloth": T + "capital_pennant", "particle": T + "capital_pennant"},
        "elements": els[:2]})
    write(A / "blockstates/capital_pennant.json", {"variants": {"": {"model": S + "block/capital/capital_pennant_pole"}}})
    item("capital_pennant", "capital/capital_pennant")


# ---------------------------------------------------------------- merlon: connected to its neighbours

def merlon():
    variants = {}
    for top in (False, True):
        for pos in (False, True):
            for neg in (False, True):
                # model +x is the merlon's clockwise side: seen from outside (north) it is on the left
                north_end = ("l" if not pos else "") + ("r" if not neg else "")
                south_end = ("l" if not neg else "") + ("r" if not pos else "")
                part = "top" if top else "face"
                tex = {"n": T + f"merlon_{part}" + (f"_{north_end}" if north_end else ""),
                       "s": T + f"merlon_{part}" + (f"_{south_end}" if south_end else ""),
                       "end": T + f"merlon_{part}_lr", "cap": T + "merlon_cap", "under": T + "rampart_coping_top",
                       "particle": T + "merlon_face"}
                h = 13 if top else 16
                body = {"from": [0, 0, 0], "to": [16, h, 16], "faces": {
                    "north": face("n", [0, 16 - h, 16, 16], "north"), "south": face("s", [0, 16 - h, 16, 16], "south"),
                    "east": face("end", [0, 16 - h, 16, 16], None if top else "east"),
                    "west": face("end", [0, 16 - h, 16, 16], None if top else "west"),
                    "down": face("under", None, "down"), "up": face("under", None, None if top else "up")}}
                els = [body]
                if top:
                    x0, x1 = (0 if neg else -1), (16 if pos else 17)
                    els.append(element((x0, 13, -1), (x1, 15, 17), "cap"))
                    els.append(element((0 if neg else 1, 15, 4), (16 if pos else 15, 16.5, 12), "cap"))
                name = f"capital/rampart_merlon_{'top' if top else 'low'}{'_p' if pos else ''}{'_n' if neg else ''}"
                write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": tex, "elements": els})
                for way, y in TURN_Y.items():
                    v = {"model": S + "block/" + name}
                    if y:
                        v["y"] = y
                    variants[f"facing={way},neg={str(neg).lower()},pos={str(pos).lower()},top={str(top).lower()}"] = v
    write(A / "blockstates/rampart_merlon.json", {"variants": variants})
    item("rampart_merlon", "capital/rampart_merlon_top")


# ---------------------------------------------------------------- arrow loop: connected up and down

def rects(solid):
    """Solid texels (x, y) of a 16 x 16 mask as few boxes: runs per row, merged upward while they match."""
    out, open_runs = [], {}
    for y in range(17):
        runs, x = [], 0
        while y < 16 and x < 16:
            if (x, y) in solid:
                x0 = x
                while x < 16 and (x, y) in solid:
                    x += 1
                runs.append((x0, x))
            else:
                x += 1
        nxt = {}
        for r in runs:
            nxt[r] = open_runs.pop(r, y)
        for (x0, x1), y0 in open_runs.items():
            out.append((x0, y0, x1, y))
        open_runs = nxt
    return out


def loop_masks(part):
    bottom_end, top_end = part in ("single", "bottom"), part in ("single", "top")
    lo, hi = (3 if bottom_end else 0), (13 if top_end else 16)
    outer = {(x, y) for y in range(lo, hi) for x in (7, 8)}
    if bottom_end:  # a round oillet at the foot of the slit
        outer |= {(x, y) for y in (4, 5) for x in (6, 7, 8, 9)}
    if top_end:
        outer |= {(x, y) for y in (10, 11) for x in (6, 7, 8, 9)}
    if part in ("middle", "single"):  # the cross slit
        outer |= {(x, y) for y in (7, 8) for x in range(4, 12)}
    inner = {(x, y) for y in range(2 if bottom_end else 0, 14 if top_end else 16) for x in range(5, 11)}
    every = {(x, y) for x in range(16) for y in range(16)}
    return every - outer, every - inner


def window_masks(part):
    """A round-headed light six texels wide through the outer skin, splayed wider inside."""
    bottom_end, top_end = part in ("single", "bottom"), part in ("single", "top")
    lo, hi = (3 if bottom_end else 0), (10 if top_end else 16)
    outer = {(x, y) for y in range(lo, hi) for x in range(5, 11)}
    if top_end:  # the round head
        outer |= {(x, 10) for x in range(6, 10)} | {(x, 11) for x in (7, 8)}
    inner = {(x, y) for y in range(2 if bottom_end else 0, 13 if top_end else 16) for x in range(3, 13)}
    every = {(x, y) for x in range(16) for y in range(16)}
    return every - outer, every - inner


def slotted(block, masks, extra=lambda part: [], textures=None):
    variants = {}
    for part in ("single", "bottom", "middle", "top"):
        outer, inner = masks(part)
        els = [element((x0, y0, 0), (x1, y1, 3), "stone") for x0, y0, x1, y1 in rects(outer)]
        els += [element((x0, y0, 3), (x1, y1, 16), "stone") for x0, y0, x1, y1 in rects(inner)]
        els += extra(part)
        name = f"capital/{block}_{part}"
        write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "ambientocclusion": False,
                                                "textures": {"stone": T + "loop_stone", "particle": T + "loop_stone", **(textures or {})},
                                                "elements": els})
        for way, y in TURN_Y.items():
            v = {"model": S + "block/" + name}
            if y:
                v["y"] = y
            variants[f"facing={way},part={part}"] = v
    write(A / f"blockstates/{block}.json", {"variants": variants})
    item(block, f"capital/{block}_single")


def arrow_loop():
    slotted("rampart_arrow_loop", loop_masks)


def sill(part):
    # a sill standing out from the face under the light
    return [element((4, 1, -1.5), (12, 3, 0), "stone")] if part in ("single", "bottom") else []


def window():
    slotted("rampart_window", window_masks, sill)


def window_lit():
    """The window with leaded glass glowing from within, full bright whatever the light outside: a lit room at night."""
    def glass(part):
        y0, y1 = (2 if part in ("single", "bottom") else 0), (13 if part in ("single", "top") else 16)
        pane = {"from": [3, y0, 3], "to": [13, y1, 3.5], "shade": False, "light_emission": 15,
                "faces": {f: {"texture": "#glass", "uv": [3, 16 - y1, 13, 16 - y0]} for f in ("north", "south")}}
        return sill(part) + [pane]
    slotted("rampart_window_lit", window_masks, glass, {"glass": T + "window_glow"})


# ---------------------------------------------------------------- portcullis and its windlass

def portcullis():
    """One course of a portcullis in the x plane (turned for z): two oak uprights per block, eight apart so they run on
    across neighbours, crossed by two iron bands standing proud of them; the bottom course ends the uprights in iron
    spikes under a bottom rail."""
    variants = {}
    for bottom in (False, True):
        els = []
        lo = 5 if bottom else 0
        for x in (2, 10):
            els.append(element((x, lo, 7), (x + 3, 16, 9), "wood"))
            if bottom:
                els.append(element((x + 0.5, 2, 7.25), (x + 2.5, 5, 8.75), "iron"))
                els.append(element((x + 1, 0, 7.5), (x + 2, 2, 8.5), "iron"))
        bands = [(5, 6.5), (11.5, 13)] if bottom else [(3.5, 5), (11.5, 13)]
        for y0, y1 in bands:
            els.append(element((0, y0, 6.5), (16, y1, 9.5), "iron"))
        name = f"capital/capital_portcullis{'_bottom' if bottom else ''}"
        write(A / f"models/block/{name}.json", {
            "parent": "minecraft:block/block", "ambientocclusion": False,
            "textures": {"wood": "minecraft:block/dark_oak_log", "iron": "minecraft:block/anvil", "particle": "minecraft:block/dark_oak_log"},
            "elements": els})
        for axis, y in (("x", 0), ("z", 90)):
            v = {"model": S + "block/" + name}
            if y:
                v["y"] = y
            variants[f"axis={axis},bottom={str(bottom).lower()}"] = v
    write(A / "blockstates/capital_portcullis.json", {"variants": variants})
    item("capital_portcullis", "capital/capital_portcullis_bottom")


def gate_winch():
    """A windlass: an oak drum on an iron axle between two timber frames, chain wound round it, spokes on one end."""
    els = [element((0, 0, 3), (3, 14, 6), "frame"), element((0, 0, 10), (3, 14, 13), "frame"),
           element((13, 0, 3), (16, 14, 6), "frame"), element((13, 0, 10), (16, 14, 13), "frame"),
           element((0, 0, 2), (3, 2, 14), "frame"), element((13, 0, 2), (16, 2, 14), "frame"),
           element((0, 9, 7), (16, 11, 9), "iron"),                       # the axle
           element((3, 6, 4), (13, 14, 12), "drum"),
           element((5, 5.5, 3.5), (6.5, 14.5, 12.5), "iron"), element((9.5, 5.5, 3.5), (11, 14.5, 12.5), "iron")]
    for angle in (0, 45, -45, 90):                                         # spokes on the west end
        els.append({"from": [-1.5, 3, 7.25], "to": [-0.5, 17, 8.75], "rotation": {"origin": [-1, 10, 8], "axis": "x", "angle": angle if angle != 90 else 0},
                    "faces": {f: face("frame") for f in FACES}} if angle != 90 else
                   element((-1.5, 9.25, 1), (-0.5, 10.75, 15), "frame"))
    name = "capital/capital_gate_winch"
    write(A / f"models/block/{name}.json", {
        "parent": "minecraft:block/block",
        "textures": {"frame": "minecraft:block/dark_oak_planks", "drum": "minecraft:block/stripped_oak_log", "iron": "minecraft:block/iron_chain",
                     "particle": "minecraft:block/dark_oak_planks"},
        "elements": els})
    write(A / "blockstates/capital_gate_winch.json", {"variants": {"": {"model": S + "block/" + name}}})
    item("capital_gate_winch", name)


# ---------------------------------------------------------------- sconce: a fire basket on an iron arm
def sconce():
    """Made facing north with the wall at z 16: a plate on the wall, an arm out to a cage basket of iron with coals and
    flames rising a block above it. The light for the outer face of the wall at night."""
    iron, coal, fire = "iron", "coal", "fire"
    els = [element((6, 3, 15), (10, 12, 16), iron),                      # wall plate
           element((7, 7, 8), (9, 8.5, 15), iron),                       # the arm
           {"from": [7.5, 2, 11.5], "to": [8.5, 9, 12.5], "rotation": {"origin": [8, 5, 12], "axis": "x", "angle": -45},
            "faces": {f: face(iron) for f in FACES}},                    # the strut under it
           element((4.5, 8, 4.5), (11.5, 9, 11.5), iron)]                # the basket's floor
    for x, z in ((4.5, 4.5), (10.5, 4.5), (4.5, 10.5), (10.5, 10.5)):
        els.append(element((x, 9, z), (x + 1, 14, z + 1), iron))         # cage bars
    for lo, hi in (((4, 13, 4), (12, 14, 5)), ((4, 13, 11), (12, 14, 12)), ((4, 13, 5), (5, 14, 11)), ((11, 13, 5), (12, 14, 11))):
        els.append(element(lo, hi, iron))                                # the rim
    els.append(element((5.5, 9, 5.5), (10.5, 11.5, 10.5), coal, faces=("up", "north", "south", "east", "west")))
    for angle in (45, -45):
        els.append({"from": [2, 10, 8], "to": [14, 28, 8], "shade": False,
                    "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": angle, "rescale": True},
                    "faces": {"north": {"texture": "#" + fire, "uv": [0, 0, 16, 16]}, "south": {"texture": "#" + fire, "uv": [0, 0, 16, 16]}}})
    name = "capital/capital_sconce"
    write(A / f"models/block/{name}.json", {
        "parent": "minecraft:block/block", "ambientocclusion": False, "render_type": "minecraft:cutout",
        "textures": {"iron": "minecraft:block/anvil", "coal": "minecraft:block/magma", "fire": "minecraft:block/campfire_fire",
                     "particle": "minecraft:block/anvil"},
        "elements": els})
    write(A / "blockstates/capital_sconce.json", {"variants": {
        f"facing={way}": ({"model": S + "block/" + name, "y": y} if y else {"model": S + "block/" + name}) for way, y in TURN_Y.items()}})
    item("capital_sconce", name)


# ---------------------------------------------------------------- corbel

def corbel():
    els = [element((0, 13, 0), (16, 16, 16), "stone"), element((3, 8, 1), (13, 13, 16), "stone"),
           element((4, 3, 6), (12, 8, 16), "stone"), element((5, 0, 11), (11, 3, 16), "stone")]
    name = "capital/rampart_corbel"
    write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
                                            "textures": {"stone": T + "corbel", "particle": T + "corbel"}, "elements": els})
    write(A / "blockstates/rampart_corbel.json", {"variants": {
        f"facing={way}": ({"model": S + "block/" + name, "y": y} if y else {"model": S + "block/" + name}) for way, y in TURN_Y.items()}})
    item("rampart_corbel", name)


# ---------------------------------------------------------------- the Cathedral's own shapes

def turned(block, model, key="facing"):
    return {f"{key}={way}": ({"model": S + "block/" + model, "y": y} if y else {"model": S + "block/" + model}) for way, y in TURN_Y.items()}


def plane(block, parts=None, render="minecraft:translucent", flat_item=True):
    """A plane two texels thick along x in the middle of the block (turned for z), its picture as seen from the south on
    both faces, so a bar drawn rising to the east rises to the east from either side."""
    variants = {}
    for k in (range(parts) if parts else (None,)):
        tex = block + ("" if k is None else f"_{k}")
        strip = lambda f: [7, 0, 9, 16] if f in ("east", "west") else [0, 7, 16, 9]
        faces = {"south": {"texture": "#pane", "uv": [0, 0, 16, 16]}, "north": {"texture": "#pane", "uv": [16, 0, 0, 16]},
                 **{f: {"texture": "#pane", "uv": strip(f), "cullface": f} for f in ("east", "west", "up", "down")}}
        write(A / f"models/block/capital/{tex}.json", {"parent": "minecraft:block/block", "ambientocclusion": False, "render_type": render,
                                                      "textures": {"pane": T + tex, "particle": T + tex},
                                                      "elements": [{"from": [0, 0, 7], "to": [16, 16, 9], "faces": faces}]})
        for axis, y in (("x", 0), ("z", 90)):
            variants[f"axis={axis}" + ("" if k is None else f",part={k}")] = {"model": S + f"block/capital/{tex}", "y": y} if y else {"model": S + f"block/capital/{tex}"}
    write(A / f"blockstates/{block}.json", {"variants": variants})
    first = block + ("_0" if parts else "")
    write(A / f"models/item/{block}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": T + first}})
    write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": S + f"item/{block}"}})


def turned_side(side, turns):
    """The side (north, north_east, ...) a quarter turn clockwise brings ``side`` to, ``turns`` times."""
    ring = ["north", "east", "south", "west"]
    return "_".join(sorted((ring[(ring.index(p) + turns) % 4] for p in side.split("_")), key=lambda p: p in ("east", "west")))


def kinds(block, top):
    """A cube in three kinds: its side from <block>_<kind>, its top and bottom ``top`` (None: the side's own)."""
    for k in range(3):
        write(A / f"models/block/capital/{block}_{k}.json", {"parent": "minecraft:block/cube_bottom_top", "textures": {
            "side": T + f"{block}_{k}", "top": T + (top or f"{block}_{k}"), "bottom": T + (top or f"{block}_{k}")}})
    write(A / f"blockstates/{block}.json", {"variants": {f"kind={k}": {"model": S + f"block/capital/{block}_{k}"} for k in range(3)}})
    item(block, f"capital/{block}_{1 if top else 0}")


def path(block):
    """A PathBlock: a cube, and fringes laid over the soil beside it."""
    write(A / f"models/block/capital/{block}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": T + block}})
    parts = [{"apply": {"model": S + f"block/capital/{block}"}}]
    for kind, box, when in (("edge", ([0, -8], [16, 0], [0, 0, 16, 8]), ("north",)), ("corner", ([16, -8], [24, 0], [8, 0, 16, 8]), ("north", "east")),
                            ("inner", ([16, -8], [24, 0], [8, 0, 16, 8]), ("north_east",))):
        (x0, z0), (x1, z1), uv = box
        h = 16.05 if kind == "edge" else 16.07
        write(A / f"models/block/capital/{block}_{kind}.json", {"ambientocclusion": False, "render_type": "minecraft:cutout", "textures": {"t": T + f"{block}_{kind}", "particle": T + block},
              "elements": [{"from": [x0, h, z0], "to": [x1, h, z1], "shade": False, "faces": {"up": {"uv": uv, "texture": "#t"}}}]})
        for turn in range(4):  # the model is the north side's (north-east corner's): turned a quarter for each next one
            parts.append({"when": {turned_side(w, turn): "true" for w in when}, "apply": {"model": S + f"block/capital/{block}_{kind}", **({"y": turn * 90} if turn else {})}})
    write(A / f"blockstates/{block}.json", {"multipart": parts})
    item(block, f"capital/{block}")


def cathedral():
    plane("cathedral_tracery", 8)
    for glass in ("crimson", "ivory", "amber"):
        plane("cathedral_glass_" + glass)
    plane("cathedral_railing", render="minecraft:cutout")
    plane("cathedral_door", 2, render="minecraft:solid")

    # arch stones: the cube with a pointed arch's curve cut out under it, in eight slices; made with the jamb's side north.
    # u runs from the open side (0) to the jamb (16); the stone stands over the curve
    curves = (lambda u: 16 * ((16 - u) / 16) ** 0.8,                            # a haunch: a block up in a block
              lambda u: 16 if u < 8 else 16 * ((16 - u) / 8) ** 0.9,            # a steep pair's lower stone
              lambda u: 0 if u >= 8 else 16 * ((8 - u) / 8) ** 0.8,             # and its upper
              lambda u: 16 * (1 - abs(u - 8) / 8) ** 0.8)                       # the point
    variants = {}
    for k, curve in enumerate(curves):
        els = []
        for i in range(8):
            foot = round(curve(16 - (2 * i + 1)) * 2) / 2
            if foot < 16:
                els.append(element((0, foot, 2 * i), (16, 16, 2 * i + 2), "stone"))
        write(A / f"models/block/capital/cathedral_arch_{k}.json", {"parent": "minecraft:block/block", "textures": {"stone": T + "cathedral_dressed", "particle": T + "cathedral_dressed"}, "elements": els})
        for way, y in TURN_Y.items():
            variants[f"facing={way},kind={k}"] = {"model": S + f"block/capital/cathedral_arch_{k}", "y": y} if y else {"model": S + f"block/capital/cathedral_arch_{k}"}
    write(A / "blockstates/cathedral_arch.json", {"variants": variants})
    item("cathedral_arch", "capital/cathedral_arch_0")

    # weathering: a slope down from the wall's side (north) in eight slices, the lowest undercut as a drip
    els = [element((0, 2 if i == 7 else 0, 2 * i), (16, round((16 - 12 * (2 * i + 1) / 16) * 2) / 2, 2 * i + 2), "stone") for i in range(8)]
    write(A / "models/block/capital/cathedral_weathering.json", {"parent": "minecraft:block/block", "textures": {"stone": T + "cathedral_dressed", "particle": T + "cathedral_dressed"}, "elements": els})
    write(A / "blockstates/cathedral_weathering.json", {"variants": turned("cathedral_weathering", "capital/cathedral_weathering")})
    item("cathedral_weathering", "capital/cathedral_weathering")
    for block in ("cathedral_carpet", "cathedral_inlay"):  # floor blocks whose top turns with facing: the carpet's border, the inlay's rays
        variants = {}
        for k in range(4):
            write(A / f"models/block/capital/{block}_{k}.json", {"parent": "minecraft:block/cube_bottom_top", "textures": {
                "side": T + f"{block}_0", "top": T + f"{block}_{k}", "bottom": T + f"{block}_0"}})
            for way, y in TURN_Y.items():
                variants[f"facing={way},kind={k}"] = {"model": S + f"block/capital/{block}_{k}", "y": y} if y else {"model": S + f"block/capital/{block}_{k}"}
        write(A / f"blockstates/{block}.json", {"variants": variants})
        item(block, f"capital/{block}_1")
    kinds("cathedral_pier", "cathedral_dressed")
    kinds("cathedral_floor", None)
    kinds("cathedral_paving", None)
    path("cathedral_gravel")
    path("cathedral_earth")
    plain("cathedral_rib", "cathedral_rib", "cathedral_rib")
    plain("cathedral_boss", "cathedral_boss", "cathedral_boss")
    plain("cathedral_sigil", "cath_sigil", "cathedral_dressed")
    plain("cathedral_banded", "cathedral_banded", "cathedral_dressed")

    # louvres: four slate boards leaning out and down in a thin stone frame
    els = [element((0, 0, 6), (1, 16, 10), "stone"), element((15, 0, 6), (16, 16, 10), "stone")]
    for k in range(4):
        els.append({"from": [1, 1 + k * 4, 5], "to": [15, 2.5 + k * 4, 11], "rotation": {"origin": [8, 1.75 + k * 4, 8], "axis": "x", "angle": 22.5},
                    "faces": {f: face("slat") for f in FACES}})
    write(A / "models/block/capital/cathedral_louvre.json", {"parent": "minecraft:block/block", "ambientocclusion": False,
                                                            "textures": {"slat": T + "cathedral_louvre", "stone": T + "cathedral_dressed", "particle": T + "cathedral_louvre"}, "elements": els})
    write(A / "blockstates/cathedral_louvre.json", {"variants": {"axis=x": {"model": S + "block/capital/cathedral_louvre"}, "axis=z": {"model": S + "block/capital/cathedral_louvre", "y": 90}}})
    item("cathedral_louvre", "capital/cathedral_louvre")

    # pinnacle: a square shaft with a gablet on each face and a string, then a crocketed spirelet to a knob
    st = "stone"
    foot = [element((3, 0, 3), (13, 2, 13), st), element((4, 2, 4), (12, 11, 12), st), element((3, 11, 3), (13, 13, 13), st), element((5, 13, 5), (11, 16, 11), st)]
    for lo, hi in (((6, 3, 3), (10, 9, 4)), ((6, 3, 12), (10, 9, 13)), ((3, 3, 6), (4, 9, 10)), ((12, 3, 6), (13, 9, 10)),          # the gablets' jambs
                   ((7, 9, 3), (9, 10.5, 4)), ((7, 9, 12), (9, 10.5, 13)), ((3, 9, 7), (4, 10.5, 9)), ((12, 9, 7), (13, 10.5, 9))):  # and points
        foot.append(element(lo, hi, st))
    spire = [element((5.5, 0, 5.5), (10.5, 4, 10.5), st), element((6, 4, 6), (10, 8, 10), st), element((6.5, 8, 6.5), (9.5, 11, 9.5), st),
             element((7, 11, 7), (9, 13, 9), st), element((6.25, 13, 6.25), (9.75, 14.5, 9.75), st), element((7.25, 14.5, 7.25), (8.75, 16, 8.75), st)]
    for y, r in ((2, 3.5), (6, 3), (9.5, 2.5)):  # crockets on the four arrises
        for sx, sz in ((-1, -1), (1, -1), (-1, 1), (1, 1)):
            cx, cz = 8 + sx * r, 8 + sz * r
            spire.append(element((cx - 0.75, y, cz - 0.75), (cx + 0.75, y + 1.5, cz + 0.75), st))
    for k, els in enumerate((foot, spire)):
        write(A / f"models/block/capital/cathedral_pinnacle_{k}.json", {"parent": "minecraft:block/block", "textures": {st: T + "cathedral_weathered", "particle": T + "cathedral_weathered"}, "elements": els})
    write(A / "blockstates/cathedral_pinnacle.json", {"variants": {f"kind={k}": {"model": S + f"block/capital/cathedral_pinnacle_{min(k, 1)}"} for k in range(3)}})
    item("cathedral_pinnacle", "capital/cathedral_pinnacle_1")

    # gargoyle: made facing north, its back in the wall at z 16: a long neck, a horned head, a gaping snout, folded wings
    els = [element((6, 6, 5), (10, 10, 16), st), element((5, 5, -1), (11, 11, 5), st), element((6, 7.5, -5), (10, 10, -1), st), element((6.5, 4.5, -4), (9.5, 6, -1), st),
           element((5, 11, 2), (6.5, 13.5, 4), st), element((9.5, 11, 2), (11, 13.5, 4), st),
           element((3.5, 8, 8), (5.5, 14, 15), st), element((10.5, 8, 8), (12.5, 14, 15), st), element((5, 3, 10), (11, 6, 16), st)]
    write(A / "models/block/capital/cathedral_gargoyle.json", {"parent": "minecraft:block/block", "textures": {st: T + "cathedral_weathered", "particle": T + "cathedral_weathered"}, "elements": els})
    write(A / "blockstates/cathedral_gargoyle.json", {"variants": turned("cathedral_gargoyle", "capital/cathedral_gargoyle")})
    item("cathedral_gargoyle", "capital/cathedral_gargoyle")

    # finial: a dull gold fleuron on a stem: a knob, four leaves, a spike
    g = "gilt"
    els = [element((7, 0, 7), (9, 9, 9), g), element((6, 3, 6), (10, 5.5, 10), g), element((5, 8, 5), (11, 10, 11), g), element((6.5, 10, 6.5), (9.5, 12, 9.5), g),
           element((7.25, 12, 7.25), (8.75, 16, 8.75), g)]
    for lo, hi in (((3, 9, 7), (5, 12, 9)), ((11, 9, 7), (13, 12, 9)), ((7, 9, 3), (9, 12, 5)), ((7, 9, 11), (9, 12, 13))):
        els.append(element(lo, hi, g))
    write(A / "models/block/capital/cathedral_finial.json", {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {g: T + "cathedral_gilt", "particle": T + "cathedral_gilt"}, "elements": els})
    write(A / "blockstates/cathedral_finial.json", {"variants": {"": {"model": S + "block/capital/cathedral_finial"}}})
    item("cathedral_finial", "capital/cathedral_finial")


# ---------------------------------------------------------------- the Temple: grove and water

def solid(name, textures, els, **extra):
    """An element model with its particle the first texture."""
    write(A / f"models/block/capital/{name}.json", {"parent": "minecraft:block/block", **extra,
                                                   "textures": {**{k: T + v for k, v in textures.items()}, "particle": T + next(iter(textures.values()))}, "elements": els})


def capped(els, tex="top"):
    """The boxes with their upward faces in another texture (a stone's mossy top)."""
    for e in els:
        if "up" in e["faces"]:
            e["faces"]["up"]["texture"] = "#" + tex
    return els


def kind_models(block, textures, kinds3, shown=1):
    """Three element models picked by kind (0 foot, 1 shaft, 2 head)."""
    for k, els in enumerate(kinds3):
        solid(f"{block}_{k}", textures, els)
    write(A / f"blockstates/{block}.json", {"variants": {f"kind={k}": {"model": S + f"block/capital/{block}_{k}"} for k in range(3)}})
    item(block, f"capital/{block}_{shown}")


def temple():
    ashlar("temple_stone", "temple_stone")
    ashlar("temple_stone_mossy", "temple_stone_mossy")
    kinds("temple_paving", None)
    path("temple_gravel")
    path("temple_earth")
    plain("temple_litter", "temple_litter", "temple_litter")
    kinds("temple_moss", None)
    path("temple_raked")
    plain("temple_bark_mossy", "temple_bark_mossy", "temple_bark")
    write(A / "models/block/capital/temple_bark.json", {"parent": "minecraft:block/cube_all", "textures": {"all": T + "temple_bark"}})
    write(A / "blockstates/temple_bark.json", {"variants": {  # bark all round: the furrows run along the axis
        "axis=y": {"model": S + "block/capital/temple_bark"}, "axis=x": {"model": S + "block/capital/temple_bark", "x": 90, "y": 90},
        "axis=z": {"model": S + "block/capital/temple_bark", "x": 90}}})
    item("temple_bark", "capital/temple_bark")
    plain("temple_bronze", "temple_bronze", "temple_bronze")
    plain("temple_sigil", "temple_sigil", "temple_dressed")
    plane("temple_lattice", render="minecraft:cutout")

    # timber: a beam lying along its axis, like a log
    write(A / "models/block/capital/temple_timber.json", {"parent": "minecraft:block/cube_column", "textures": {"end": T + "temple_timber_end", "side": T + "temple_timber"}})
    write(A / "blockstates/temple_timber.json", {"variants": {
        "axis=y": {"model": S + "block/capital/temple_timber"}, "axis=x": {"model": S + "block/capital/temple_timber", "x": 90, "y": 90},
        "axis=z": {"model": S + "block/capital/temple_timber", "x": 90}}})
    item("temple_timber", "capital/temple_timber")

    # post: ten texels square; a bronze shoe at its foot, a carved collar round its shaft, a bolster under the beam
    w, b = "wood", "bronze"
    shaft = lambda y0, y1: element((3, y0, 3), (13, y1, 13), w)
    kind_models("temple_post", {w: "temple_timber", b: "temple_bronze"}, (
        [shaft(0, 16), element((2, 0, 2), (14, 4, 14), b)],
        [shaft(0, 16), element((2.5, 7, 2.5), (13.5, 9, 13.5), w)],
        [shaft(0, 10), element((1, 10, 1), (15, 13, 15), w), element((0, 13, 0), (16, 16, 16), w)]))

    # column: eight-sided from two crossed boxes; a plinth and torus, the drum, a capital under a square abacus
    st = "stone"
    drum = lambda y0, y1: [element((2, y0, 4), (14, y1, 12), st), element((4, y0, 2), (12, y1, 14), st)]
    kind_models("temple_column", {st: "temple_column"}, (
        [element((0, 0, 0), (16, 3, 16), st), element((1, 3, 1), (15, 5, 15), st)] + drum(5, 16),
        drum(0, 16),
        drum(0, 11) + [element((1, 11, 1), (15, 13, 15), st), element((0, 13, 0), (16, 16, 16), st)]))

    # standing stone: never dressed, tapering to an uneven point; the sign pecked into its middle, north and south
    middle = element((3, 0, 4), (13, 16, 12), st)
    for f in ("north", "south"):
        middle["faces"][f]["texture"] = "#sigil"
    kind_models("temple_monolith", {st: "temple_monolith", "foot": "temple_boulder", "sigil": "temple_monolith_sigil", "top": "temple_boulder_top"}, (
        capped([element((2, 0, 4), (14, 16, 12), st), element((1, 0, 3), (15, 4, 13), "foot")]),
        [middle],
        capped([element((3, 0, 5), (13, 9, 11), st), element((4, 9, 5), (12, 13, 11), st), element((6, 13, 5), (11, 16, 11), st)])))

    # bracket: made facing north with the post behind it at z 16: a knee brace curving from low on the post up and out
    # to under the beam, six stepped boxes along a quarter curve, and a pad under the beam
    els = []
    for i in range(6):
        a = math.radians(8.13 + i * 14.75)
        z, y, r = 14.142 * math.cos(a), 14.142 * math.sin(a), 2 if i in (0, 5) else 2.5
        els.append(element((6, max(0, round((y - r) * 2) / 2), max(0, round((z - r) * 2) / 2)), (10, min(16, round((y + r) * 2) / 2), min(16, round((z + r) * 2) / 2)), w))
    els.append(element((5, 14, 0), (11, 16, 6), w))
    solid("temple_bracket", {w: "temple_timber"}, els)
    write(A / "blockstates/temple_bracket.json", {"variants": turned("temple_bracket", "capital/temple_bracket")})
    item("temple_bracket", "capital/temple_bracket")

    # rill: dressed stone with a gutter in its top; the water stands three texels deep in it and runs out through the
    # open sides (the model is the north side's, turned for the others); a closed side wears a rim
    tex = {st: "temple_dressed", "water": "temple_water"}
    solid("temple_channel", tex, [element((0, 0, 0), (16, 11, 16), st), element((5, 11, 5), (11, 14, 11), "water", faces=("up",))]
          + [element((x, 11, z), (x + 5, 16, z + 5), st) for x in (0, 11) for z in (0, 11)])
    solid("temple_channel_open", tex, [element((5, 11, 0), (11, 14, 5), "water", faces=("up", "north"))])
    solid("temple_channel_rim", tex, [element((5, 11, 0), (11, 16, 5), st)])
    parts = [{"apply": {"model": S + "block/capital/temple_channel"}}]
    for turn, side in enumerate(TURN_Y):
        for open_, model in (("true", "temple_channel_open"), ("false", "temple_channel_rim")):
            parts.append({"when": {side: open_}, "apply": {"model": S + f"block/capital/{model}", **({"y": turn * 90} if turn else {})}})
    write(A / "blockstates/temple_channel.json", {"multipart": parts})
    item("temple_channel", "capital/temple_channel")

    # stepping stone: a rounded boulder standing a block high in the pond
    solid("temple_stepping_stone", {st: "temple_boulder", "top": "temple_boulder_top"}, capped([
        element((2, 0, 2), (14, 14, 14), st), element((3, 14, 3), (13, 16, 13), st), element((1, 0, 4), (15, 13, 12), st), element((4, 0, 1), (12, 13, 15), st)]))
    write(A / "blockstates/temple_stepping_stone.json", {"variants": {"": {"model": S + "block/capital/temple_stepping_stone"}}})
    item("temple_stepping_stone", "capital/temple_stepping_stone")


# ---------------------------------------------------------------- the Library: stone, brick and oak

def round_curve(k, u):
    """How high (0..1) the opening stands in an arch stone of kind k at u (0 at the jamb's side .. 1): round arches of
    radius 2.5 (kinds 0 crown, 1 shoulder, 2 haunch) and 1.5 (3 haunch, 4 shoulder, 5 crown), as CapitalLibraryShape sets them."""
    t = abs(u - 0.5) if k in (0, 5) else 2.5 - u if k == 2 else 1.5 - u
    y = math.sqrt(max(0, (6.25 if k <= 2 else 2.25) - t * t)) - (1 if k in (2, 4, 5) else 0 if k == 3 else 2)
    return max(0, min(1, y))


def square_stone():
    """The Great Square's arcade stone: ashlar, dressed stone and its slab, a column and arch stones, cut as the Library's."""
    ashlar("square_ashlar", "square_dressed")
    plain("square_dressed", "square_dressed", "square_dressed")
    jar_path = next(p for p in (ROOT / "build/moddev/artifacts").glob("minecraft-patched-*.jar") if "sources" not in p.name)
    with zipfile.ZipFile(jar_path) as jar:
        copied(jar, "square_dressed_slab", "stone_brick_slab", "square_dressed", "square_dressed", "square_dressed")
    st = "stone"
    drum = lambda y0, y1: [element((3, y0, 5), (13, y1, 11), st), element((5, y0, 3), (11, y1, 13), st), element((4, y0, 4), (12, y1, 12), st)]
    kind_models("square_column", {st: "square_column", "cut": "square_dressed"}, (
        [element((0, 0, 0), (16, 3, 16), "cut"), element((1, 3, 1), (15, 5, 15), "cut"), element((2, 5, 2), (14, 6, 14), "cut")] + drum(6, 16),
        drum(0, 16),
        drum(0, 9) + [element((2, 9, 2), (14, 10, 14), "cut"), element((1, 10, 1), (15, 13, 15), "cut"), element((0, 13, 0), (16, 16, 16), "cut")]))
    variants = {}
    for k in range(6):
        els = []
        for i in range(16):
            foot = round(round_curve(k, (2 * i + 1) / 32) * 64) / 4
            if foot < 16:
                els.append(element((0, foot, i), (16, 16, i + 1), st))
        write(A / f"models/block/capital/square_arch_{k}.json", {"parent": "minecraft:block/block", "textures": {st: T + "square_dressed", "particle": T + "square_dressed"}, "elements": els})
        for way, y in TURN_Y.items():
            variants[f"facing={way},kind={k}"] = {"model": S + f"block/capital/square_arch_{k}", "y": y} if y else {"model": S + f"block/capital/square_arch_{k}"}
    write(A / "blockstates/square_arch.json", {"variants": variants})
    item("square_arch", "capital/square_arch_2")


def market():
    """The Market Hall: rose sandstone (connected like the ashlar), its cut stone, column, arch stones, gable coping and
    finial; grey oak beams, a knee brace; lime plaster; oak louvres. Its slabs, stairs and shingles are in shapes()."""
    ashlar("market_stone", "market_dressed")
    plain("market_string", "market_string", "market_dressed")
    plain("market_plaster", "market_plaster", "market_plaster")
    plain("market_louvre", "market_louvre", "market_planks")
    write(A / "models/block/capital/market_beam.json", {"parent": "minecraft:block/cube_column", "textures": {"end": T + "market_beam_end", "side": T + "market_beam"}})
    write(A / "blockstates/market_beam.json", {"variants": {
        "axis=y": {"model": S + "block/capital/market_beam"}, "axis=x": {"model": S + "block/capital/market_beam", "x": 90, "y": 90},
        "axis=z": {"model": S + "block/capital/market_beam", "x": 90}}})
    item("market_beam", "capital/market_beam")
    st = "stone"
    drum = lambda y0, y1: [element((3, y0, 5), (13, y1, 11), st), element((5, y0, 3), (11, y1, 13), st), element((4, y0, 4), (12, y1, 12), st)]
    kind_models("market_column", {st: "market_column", "cut": "market_dressed"}, (
        [element((0, 0, 0), (16, 3, 16), "cut"), element((1, 3, 1), (15, 5, 15), "cut"), element((2, 5, 2), (14, 6, 14), "cut")] + drum(6, 16),
        drum(0, 16),
        drum(0, 9) + [element((2, 9, 2), (14, 10, 14), "cut"), element((1, 10, 1), (15, 13, 15), "cut"), element((0, 13, 0), (16, 16, 16), "cut")]))
    variants = {}
    for k in range(6):
        els = []
        for i in range(16):
            foot = round(round_curve(k, (2 * i + 1) / 32) * 64) / 4
            if foot < 16:
                els.append(element((0, foot, i), (16, 16, i + 1), st))
        write(A / f"models/block/capital/market_arch_{k}.json", {"parent": "minecraft:block/block", "textures": {st: T + "market_dressed", "particle": T + "market_dressed"}, "elements": els})
        for way, y in TURN_Y.items():
            variants[f"facing={way},kind={k}"] = {"model": S + f"block/capital/market_arch_{k}", "y": y} if y else {"model": S + f"block/capital/market_arch_{k}"}
    write(A / "blockstates/market_arch.json", {"variants": variants})
    item("market_arch", "capital/market_arch_2")
    solid("market_rake", {st: "market_dressed"}, [element((0, 0, 2 * i), (16, 2 * i + 2, 2 * i + 2), st) for i in range(8)])
    w, els = "wood", []
    for i in range(6):
        a = math.radians(8.13 + i * 14.75)
        z, y, r = 14.142 * math.cos(a), 14.142 * math.sin(a), 2 if i in (0, 5) else 2.5
        els.append(element((6, max(0, round((y - r) * 2) / 2), max(0, round((z - r) * 2) / 2)), (10, min(16, round((y + r) * 2) / 2), min(16, round((z + r) * 2) / 2)), w))
    els.append(element((5, 14, 0), (11, 16, 6), w))
    solid("market_bracket", {w: "market_beam"}, els)
    for block in ("market_rake", "market_bracket"):
        write(A / f"blockstates/{block}.json", {"variants": turned(block, f"capital/{block}")})
        item(block, f"capital/{block}")
    solid("market_finial", {st: "market_dressed"}, [element((3, 0, 3), (13, 2, 13), st), element((5, 2, 5), (11, 4, 11), st), element((6, 4, 6), (10, 12, 10), st),
                                                     element((4.5, 6, 4.5), (11.5, 7, 11.5), st), element((5, 12, 5), (11, 13, 11), st), element((7, 13, 7), (9, 16, 9), st)])
    write(A / "blockstates/market_finial.json", {"variants": {"": {"model": S + "block/capital/market_finial"}}})
    item("market_finial", "capital/market_finial")


def bank():
    """The Bank: rusticated and smooth granite (connected like the ashlar), its cut stone and cornice, the fluted column,
    arch stones, half slopes for the pediment's coping and the lead roof, lead, marble, the coffered ceiling with parquet
    on top, walnut panelling, the bronze window grille and the forecourt's paving. Its slabs and stairs are in shapes()."""
    ashlar("bank_rustic", "bank_dressed")
    ashlar("bank_stone", "bank_dressed")
    plain("bank_cornice", "bank_cornice", "bank_dressed")
    plain("bank_lead", "bank_lead", "bank_lead")
    plain("bank_panel", "bank_panel", "bank_panel")
    kinds("bank_marble", None)
    kinds("bank_paving", None)
    plane("bank_grille", render="minecraft:translucent")
    write(A / "models/block/capital/bank_ceiling.json", {"parent": "minecraft:block/cube_bottom_top",
                                                        "textures": {"side": T + "bank_dressed", "top": T + "bank_parquet", "bottom": T + "bank_coffer"}})
    write(A / "blockstates/bank_ceiling.json", {"variants": {"": {"model": S + "block/capital/bank_ceiling"}}})
    item("bank_ceiling", "capital/bank_ceiling")
    st = "stone"
    drum = lambda y0, y1: [element((3, y0, 5), (13, y1, 11), st), element((5, y0, 3), (11, y1, 13), st), element((4, y0, 4), (12, y1, 12), st)]
    kind_models("bank_column", {st: "bank_column", "cut": "bank_dressed"}, (
        [element((0, 0, 0), (16, 2, 16), "cut"), element((1, 2, 1), (15, 4, 15), "cut"), element((2, 4, 2), (14, 5, 14), "cut"), element((2.5, 5, 2.5), (13.5, 6, 13.5), "cut")] + drum(6, 16),
        drum(0, 16),
        drum(0, 8) + [element((2.5, 8, 2.5), (13.5, 9, 13.5), "cut"), element((1.5, 9, 1.5), (14.5, 11, 14.5), "cut"), element((0.5, 11, 0.5), (15.5, 13, 15.5), "cut"),
                      element((0, 13, 0), (16, 16, 16), "cut")]))
    variants = {}
    for k in range(6):
        els = []
        for i in range(16):
            foot = round(round_curve(k, (2 * i + 1) / 32) * 64) / 4
            if foot < 16:
                els.append(element((0, foot, i), (16, 16, i + 1), st))
        write(A / f"models/block/capital/bank_arch_{k}.json", {"parent": "minecraft:block/block", "textures": {st: T + "bank_dressed", "particle": T + "bank_dressed"}, "elements": els})
        for way, y in TURN_Y.items():
            variants[f"facing={way},kind={k}"] = {"model": S + f"block/capital/bank_arch_{k}", "y": y} if y else {"model": S + f"block/capital/bank_arch_{k}"}
    write(A / "blockstates/bank_arch.json", {"variants": variants})
    item("bank_arch", "capital/bank_arch_2")
    # half slopes, made with the low side north: kind 0 rises from 0 to 8 across the block, kind 1 from 8 to 16; sixteen
    # slices, so the slope reads as a plane, not as steps; the coping has a drip under its low edge
    for block, tex in (("bank_rake", "bank_dressed"), ("bank_lead_slope", "bank_lead")):
        variants = {}
        for k in range(2):
            els = [element((0, 0, i), (16, round((8 * k + (i + 0.5) / 2) * 2) / 2, i + 1), st) for i in range(16)]
            if block == "bank_rake" and k == 0:
                els.append(element((0, -1, 0), (16, 0, 1.5), st))
            write(A / f"models/block/capital/{block}_{k}.json", {"parent": "minecraft:block/block", "textures": {st: T + tex, "particle": T + tex}, "elements": els})
        for k in range(6):
            for way, y in TURN_Y.items():
                m = S + f"block/capital/{block}_{k % 2}"
                variants[f"facing={way},kind={k}"] = {"model": m, "y": y} if y else {"model": m}
        write(A / f"blockstates/{block}.json", {"variants": variants})
        item(block, f"capital/{block}_0")


def order():
    """The Order Hall: ironstone (connected like the ashlar), the buff sandstone's arch stones in sixteen slices, the
    black-and-white frame in 4 x 4 bays (as capital_timber_frame), the tarred beam, plaster and the hall's floor. The
    sandstone's and boards' slabs and stairs are in shapes()."""
    ashlar("order_stone", "order_dressed")
    plain("order_plaster", "order_plaster", "order_plaster")
    kinds("order_floor", None)
    st = "stone"
    variants = {}
    for k in range(6):
        els = []
        for i in range(16):
            foot = round(round_curve(k, (2 * i + 1) / 32) * 64) / 4
            if foot < 16:
                els.append(element((0, foot, i), (16, 16, i + 1), st))
        write(A / f"models/block/capital/order_arch_{k}.json", {"parent": "minecraft:block/block", "textures": {st: T + "order_dressed", "particle": T + "order_dressed"}, "elements": els})
        for way, y in TURN_Y.items():
            variants[f"facing={way},kind={k}"] = {"model": S + f"block/capital/order_arch_{k}", "y": y} if y else {"model": S + f"block/capital/order_arch_{k}"}
    write(A / "blockstates/order_arch.json", {"variants": variants})
    item("order_arch", "capital/order_arch_2")
    write(A / "models/block/capital/order_beam.json", {"parent": "minecraft:block/cube_column", "textures": {"end": T + "order_beam_end", "side": T + "order_beam"}})
    write(A / "blockstates/order_beam.json", {"variants": {"axis=y": {"model": S + "block/capital/order_beam"}, "axis=x": {"model": S + "block/capital/order_beam", "x": 90, "y": 90},
                                                       "axis=z": {"model": S + "block/capital/order_beam", "x": 90}}})
    item("order_beam", "capital/order_beam")
    variants = {}
    for p in range(3):
        for u in range(4):
            for v in range(4):
                fwd, back = [u * 4, v * 4, u * 4 + 4, v * 4 + 4], [u * 4 + 4, v * 4, u * 4, v * 4 + 4]
                faces = {"south": {"texture": "#bay", "uv": fwd, "cullface": "south"}, "north": {"texture": "#bay", "uv": back, "cullface": "north"}}
                for f in ("east", "west", "up", "down"):
                    faces[f] = {"texture": "#beam", "cullface": f}
                name = f"capital/order_frame_{p}_{u}{v}"
                write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": {"bay": T + f"order_frame_{p}", "beam": T + "order_beam", "particle": T + f"order_frame_{p}"},
                                                         "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]})
                variants[f"axis=x,pattern={p},u={u},v={v}"] = {"model": S + "block/" + name}
                variants[f"axis=z,pattern={p},u={u},v={v}"] = {"model": S + "block/" + name, "y": 90}
    write(A / "blockstates/order_frame.json", {"variants": variants})
    item("order_frame", "capital/order_frame_0_11")
    # the bargeboard along a gable's 45 degree rake: a tarred board ten texels deep in sixteen slices, its top on the line
    # through the stair roof's upper corners (so the steps hide behind it), made with its high side north
    wd = "wood"
    els = [element((5, 24 - i - 0.5 - 10, i), (11, 24 - i - 0.5, i + 1), wd) for i in range(16)]
    write(A / "models/block/capital/order_barge.json", {"parent": "minecraft:block/block", "textures": {wd: T + "order_beam", "particle": T + "order_beam"}, "elements": els})
    write(A / "blockstates/order_barge.json", {"variants": {f"facing={way},kind={k}": ({"model": S + "block/capital/order_barge", "y": y} if y else {"model": S + "block/capital/order_barge"})
                                                          for way, y in TURN_Y.items() for k in range(6)}})
    item("order_barge", "capital/order_barge")
    # the East Craft Market's verge: the roof's last column at a gable as one 45 degree board the full cell wide and a
    # block deep, its top on the stair roof's upper corners, shingled on top and tarred on its faces (high side north)
    els = []
    for i in range(16):
        top = 24 - i - 0.5
        els.append({"from": [0, top - 16, i], "to": [16, top, i + 1], "faces": {
            "up": face("sh", [0, i, 16, i + 1]), "north": face("sh", [0, 0, 16, 1]), "south": face("sh", [0, 15, 16, 16]),
            "west": face("wd", [i, 0, i + 1, 16]), "east": face("wd", [15 - i, 0, 16 - i, 16]), "down": face("wd", [0, i, 16, i + 1])}})
    write(A / "models/block/capital/eastmarket_verge.json", {"parent": "minecraft:block/block", "textures": {"sh": T + "eastmarket_shingle", "wd": T + "order_beam", "particle": T + "eastmarket_shingle"}, "elements": els})
    write(A / "blockstates/eastmarket_verge.json", {"variants": {f"facing={way}": ({"model": S + "block/capital/eastmarket_verge", "y": y} if y else {"model": S + "block/capital/eastmarket_verge"}) for way, y in TURN_Y.items()}})
    item("eastmarket_verge", "capital/eastmarket_verge")


def library():
    ashlar("library_ashlar", "library_dressed")
    ashlar("library_brick", "library_brick")
    plain("library_string", "library_string", "library_dressed")
    plain("library_cornice", "library_cornice", "library_dressed")
    kinds("library_sigil", "library_dressed")
    kinds("library_pier", "library_dressed")
    kinds("library_paving", None)
    path("library_gravel")
    plain("library_parquet", "library_parquet", "library_parquet")
    plain("library_panel", "library_panel", "library_planks")
    plane("library_leaded", 3)
    state = json.loads((A / "blockstates/library_leaded.json").read_text(encoding="utf-8"))  # PlaneBlock has parts 0..7: the unused ones show the plain glass
    state["variants"].update({k.replace("part=0", f"part={n}"): v for k, v in list(state["variants"].items()) if "part=0" in k for n in range(3, 8)})
    write(A / "blockstates/library_leaded.json", state)
    plane("library_balustrade", render="minecraft:cutout")
    write(A / "models/block/capital/library_beam.json", {"parent": "minecraft:block/cube_column", "textures": {"end": T + "library_beam_end", "side": T + "library_beam"}})
    write(A / "blockstates/library_beam.json", {"variants": {
        "axis=y": {"model": S + "block/capital/library_beam"}, "axis=x": {"model": S + "block/capital/library_beam", "x": 90, "y": 90},
        "axis=z": {"model": S + "block/capital/library_beam", "x": 90}}})
    item("library_beam", "capital/library_beam")

    # arch stones in eight slices, made with the jamb's side north; the window head hangs its glass under the curve
    st = "stone"
    for block, glazed in (("library_arch", False), ("library_window_head", True)):
        variants = {}
        for k in range(6):
            els = []
            for i in range(16):  # sixteen slices: the soffit reads as a curve, not as steps
                foot = round(round_curve(k, (2 * i + 1) / 32) * 64) / 4
                if foot < 16:
                    els.append(element((0, foot, i), (16, 16, i + 1), st))
                if glazed and foot > 0:
                    els.append(element((7, 0, i), (9, foot, i + 1), "glass", faces=("east", "west")))
            tex = {st: T + "library_dressed", "particle": T + "library_dressed", **({"glass": T + "library_leaded_0"} if glazed else {})}
            write(A / f"models/block/capital/{block}_{k}.json", {"parent": "minecraft:block/block", **({"render_type": "minecraft:translucent"} if glazed else {}), "textures": tex, "elements": els})
            for way, y in TURN_Y.items():
                variants[f"facing={way},kind={k}"] = {"model": S + f"block/capital/{block}_{k}", "y": y} if y else {"model": S + f"block/capital/{block}_{k}"}
        write(A / f"blockstates/{block}.json", {"variants": variants})
        item(block, f"capital/{block}_2")

    # plinth: a battered base, three courses (row 0 the foot, 1 over it, 2 the moulded top course); a skirt of stone stands
    # out of each side that is set (toward the open air), three texels at the ground and one under the moulding
    def skirt(lo, hi, corner=False):
        d = -lo[2]
        uv = {"north": [0, 16 - hi[1], 16, 16 - lo[1]], "up": [0, 0, 16, d], "down": [0, 0, 16, d], "west": [0, 16 - hi[1], d, 16 - lo[1]], "east": [0, 16 - hi[1], d, 16 - lo[1]]}
        if corner:
            return element((16, lo[1], -d), (16 + d, hi[1], 0), "stone", faces=("north", "east", "up", "down"), uvs=dict(uv, north=[0, 16 - hi[1], d, 16 - lo[1]], up=[0, 0, d, d], down=[0, 0, d, d]))
        return element(lo, hi, "stone", faces=("north", "west", "east", "up", "down"), uvs=uv)
    rows = ([(4 * i, 4 * i + 4, 3 - i * 0.25) for i in range(4)], [(4 * i, 4 * i + 4, 2 - i * 0.25) for i in range(4)], [(0, 8, 1), (8, 12, 2), (12, 14, 1)])
    multi = []
    for k, row in enumerate(rows):
        write(A / f"models/block/capital/library_plinth_{k}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": T + f"library_plinth_{k}"}})
        solid(f"library_plinth_skirt_{k}", {"stone": f"library_plinth_{k}"}, [skirt((0, a, -d), (16, b, 0)) for a, b, d in row])
        solid(f"library_plinth_corner_{k}", {"stone": f"library_plinth_{k}"}, [skirt((0, a, -d), (16, b, 0), True) for a, b, d in row])
        multi.append({"when": {"row": str(k)}, "apply": {"model": S + f"block/capital/library_plinth_{k}"}})
        sides = ("north", "east", "south", "west")
        for q, side in enumerate(sides):
            turn = {"y": 90 * q} if q else {}
            multi.append({"when": {"row": str(k), side: "true"}, "apply": {"model": S + f"block/capital/library_plinth_skirt_{k}", **turn}})
            multi.append({"when": {"row": str(k), side: "true", sides[(q + 1) % 4]: "true"}, "apply": {"model": S + f"block/capital/library_plinth_corner_{k}", **turn}})
    write(A / "blockstates/library_plinth.json", {"multipart": multi})
    item("library_plinth", "capital/library_plinth_0")
    # rake: a gable's coping climbing from its low side (north) at the roof's pitch, the wall's stone under it
    solid("library_rake", {st: "library_dressed"}, [element((0, 0, 2 * i), (16, 2 * i + 2, 2 * i + 2), st) for i in range(8)])
    # weathering: a slope down from the wall's side (north), the lowest slice undercut as a drip
    solid("library_weathering", {st: "library_dressed"}, [element((0, 2 if i == 7 else 0, 2 * i), (16, round((16 - 12 * (2 * i + 1) / 16) * 2) / 2, 2 * i + 2), st) for i in range(8)])
    # bracket: a knee brace curving from low on the post (behind it, z 16) up and out to under the beam
    w, els = "wood", []
    for i in range(6):
        a = math.radians(8.13 + i * 14.75)
        z, y, r = 14.142 * math.cos(a), 14.142 * math.sin(a), 2 if i in (0, 5) else 2.5
        els.append(element((6, max(0, round((y - r) * 2) / 2), max(0, round((z - r) * 2) / 2)), (10, min(16, round((y + r) * 2) / 2), min(16, round((z + r) * 2) / 2)), w))
    els.append(element((5, 14, 0), (11, 16, 6), w))
    solid("library_bracket", {w: "library_beam"}, els)
    for block in ("library_rake", "library_weathering", "library_bracket"):
        write(A / f"blockstates/{block}.json", {"variants": turned(block, f"capital/{block}")})
        item(block, f"capital/{block}")

    # column: eight-sided from two crossed boxes; a plinth and torus, the drum, a capital under a square abacus
    drum = lambda y0, y1: [element((3, y0, 5), (13, y1, 11), st), element((5, y0, 3), (11, y1, 13), st), element((4, y0, 4), (12, y1, 12), st)]
    kind_models("library_column", {st: "library_column", "cut": "library_dressed"}, (
        [element((0, 0, 0), (16, 3, 16), "cut"), element((1, 3, 1), (15, 5, 15), "cut"), element((2, 5, 2), (14, 6, 14), "cut")] + drum(6, 16),
        drum(0, 16),
        drum(0, 9) + [element((2, 9, 2), (14, 10, 14), "cut"), element((1, 10, 1), (15, 13, 15), "cut"), element((0, 13, 0), (16, 16, 16), "cut")]))

    # finial: a stone ball on a moulded neck
    solid("library_finial", {st: "library_dressed"}, [element((4, 0, 4), (12, 2, 12), st), element((6, 2, 6), (10, 5, 10), st), element((5, 5, 3.5), (11, 13, 12.5), st),
                                                      element((3.5, 5, 5), (12.5, 13, 11), st), element((4, 6, 4), (12, 12, 12), st), element((5, 4, 5), (11, 14, 11), st)])
    write(A / "blockstates/library_finial.json", {"variants": {"": {"model": S + "block/capital/library_finial"}}})
    item("library_finial", "capital/library_finial")

    # armillary: a brass stem with a knop; over it three thin rings about a small globe, an axis through them
    b = "brass"
    ring = lambda lo, hi, axis: [element(tuple(l if a != axis else 7.5 for a, l in enumerate(lo)), tuple(h if a != axis else 8.5 for a, h in enumerate(hi)), b)]
    hoop = []
    for axis in (0, 2):  # two upright rings crossing, each a frame of four bars
        u = 2 if axis == 0 else 0
        for lo, hi in (((1, 1), (15, 2)), ((1, 14), (15, 15)), ((1, 2), (2, 14)), ((14, 2), (15, 14))):
            p0, p1 = [7.5, lo[1], 7.5], [8.5, hi[1], 8.5]
            p0[u], p1[u] = lo[0], hi[0]
            hoop.append(element(tuple(p0), tuple(p1), b))
    for lo, hi in (((1, 7.5, 1), (15, 8.5, 2)), ((1, 7.5, 14), (15, 8.5, 15)), ((1, 7.5, 2), (2, 8.5, 14)), ((14, 7.5, 2), (15, 8.5, 14))):  # the level ring
        hoop.append(element(lo, hi, b))
    hoop += [element((6, 6, 6), (10, 10, 10), b), element((7.5, 0, 7.5), (8.5, 16, 8.5), b)]
    stem = [element((5, 0, 5), (11, 2, 11), b), element((7, 2, 7), (9, 16, 9), b), element((6, 8, 6), (10, 11, 10), b)]
    kind_models("library_armillary", {b: "library_brass"}, (stem, hoop, hoop))

    # bookcase: books on the side it faces (north) and on its back, oak ends and top; three pictures of each kind at random
    variants = {}
    for k in range(4):
        for v in range(3):
            write(A / f"models/block/capital/library_shelf_{k}_{v}.json", {"parent": "minecraft:block/cube", "textures": {
                "north": T + f"library_shelf_{k}_{v}", "south": T + f"library_shelf_{k}_{(v + 1) % 3}", "east": T + "library_panel", "west": T + "library_panel",
                "up": T + "library_planks", "down": T + "library_planks", "particle": T + "library_planks"}})
        for way, y in TURN_Y.items():
            variants[f"facing={way},kind={k}"] = [{"model": S + f"block/capital/library_shelf_{k}_{v}", **({"y": y} if y else {})} for v in range(3)]
    write(A / "blockstates/library_shelf.json", {"variants": variants})
    item("library_shelf", "capital/library_shelf_3_0")


# ---------------------------------------------------------------- plain cubes, slabs and stairs

def banner():
    write(A / "models/block/capital/capital_banner.json", {"textures": {"particle": T + "capital_banner_cloth"}})
    write(A / "blockstates/capital_banner.json", {"variants": {"": {"model": S + "block/capital/capital_banner"}}})
    write(A / "models/item/capital_banner.json", {"parent": "minecraft:item/generated", "textures": {"layer0": S + "item/capital_banner"}})
    write(A / "items/capital_banner.json", {"model": {"type": "minecraft:model", "model": S + "item/capital_banner"}})


def plain(block, side, top):
    write(A / f"models/block/capital/{block}.json", {"parent": "minecraft:block/cube_bottom_top",
                                                    "textures": {"side": T + side, "top": T + top, "bottom": T + top}})
    write(A / f"blockstates/{block}.json", {"variants": {"": {"model": S + f"block/capital/{block}"}}})
    item(block, f"capital/{block}")


def copied(jar, ours, theirs, side, top, full):
    """The game's blockstate and models for ``theirs`` renamed to ``ours``, with our side and top textures."""
    state = jar.read(f"assets/minecraft/blockstates/{theirs}.json").decode()
    for ref in sorted(set(re.findall(rf'"minecraft:block/({theirs}(?:_[a-z_]+)?)"', state))):
        model = json.loads(jar.read(f"assets/minecraft/models/block/{ref}.json").decode())
        model["textures"] = {k: T + (side if k == "side" else top) for k in model["textures"]}
        write(A / f"models/block/capital/{ref.replace(theirs, ours, 1)}.json", model)
    state = re.sub(rf'"minecraft:block/{theirs}(_[a-z_]+)?"', lambda m: f'"{S}block/capital/{ours}{m[1] or ""}"', state)
    state = state.replace('"minecraft:block/stone_bricks"', f'"{S}block/capital/{full}"')
    write(A / f"blockstates/{ours}.json", json.loads(state))
    item(ours, f"capital/{ours}")


def varied(blocks, tex, alts):
    """Each of the blocks drawn at random with ``tex`` or one of its ``alts`` (tex_b, ...): a big roof is not one even plane."""
    for block in blocks:
        path = A / f"blockstates/{block}.json"
        state = json.loads(path.read_text(encoding="utf-8"))
        models = sorted({v["model"] for v in state["variants"].values()})
        state["variants"] = {k: [dict(v, weight=5)] + [dict(v, model=v["model"] + "_" + a, weight=2) for a in alts] for k, v in state["variants"].items()}
        write(path, state)
        for m in models:
            src = (A / f"models/{m.split(':')[1]}.json").read_text(encoding="utf-8")
            for a in alts:
                write(A / f"models/{m.split(':')[1]}_{a}.json", json.loads(src.replace(f'{T}{tex}"', f'{T}{tex}_{a}"')))


def arena():
    """The Arena (docs/capital-plan.md, "Arena: bygget"): travertine, the pale dressed limestone (its slab and stairs are
    in shapes()), sand and paving in three kinds, the round arch stones four and two wide, and the curve stones of
    arena_curve.py: a block cut by an upright plane in 16 angles a quarter and 15 fills, sixteen slices to a face; the
    dressed one also in three mouldings (band, cornice, plinth); the bench a band of oak along the plane."""
    import arena_curve as ac
    plain("arena_travertine", "arena_travertine", "arena_travertine")
    kinds("arena_sand", None)
    kinds("arena_paving", None)

    def uvs(lo, hi):
        x0, y0, z0 = lo
        x1, y1, z1 = hi
        return {"up": [x0, z0, x1, z1], "down": [x0, z0, x1, z1], "north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0],
                "west": [z0, 16 - y1, z1, 16 - y0], "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0]}

    def curve(block, tex, profiles, bench=False):
        variants = {}
        for prof in profiles:
            for a in range(ac.ANGLES):
                for f in range(1, ac.FILLS):
                    els = []
                    for b in ac.slabs(a, f, prof or 0, bench):
                        lo = tuple(round(v * 16, 3) for v in b[:3])
                        hi = tuple(round(v * 16, 3) for v in b[3:])
                        els.append(element(lo, hi, "t", uvs=uvs(lo, hi)))
                    name = f"capital/{block}_" + (f"{prof}_" if prof is not None else "") + f"{a}_{f}"
                    write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "ambientocclusion": False,
                                                             "textures": {"t": T + tex, "particle": T + tex}, "elements": els})
                    for way, y in TURN_Y.items():
                        key = f"angle={a},facing={way},fill={f}" + (f",profile={prof}" if prof is not None else "")
                        variants[key] = {"model": S + "block/" + name, "y": y} if y else {"model": S + "block/" + name}
        write(A / f"blockstates/{block}.json", {"variants": variants})
        item(block, f"capital/{block}_" + ("0_" if profiles != [None] else "") + "4_12")
    curve("arena_curve", "arena_travertine", [None])
    curve("arena_curve_dressed", "arena_dressed", [0, 1, 2, 3])
    curve("arena_bench", "arena_oak", [None], bench=True)
    # the round arch stones (facing: the jamb's side; the opening under the curve, u from the jamb at z 0): 0 the
    # four-wide arch's stone at the jamb on the springing row, 1 the one over it, 2 the crown beside the middle, 3 the
    # two-wide arch's stone; 4 and 5 as 0
    def high(k, u):
        if k == 3:
            t = 1 - u
            return max(0, min(1, math.sqrt(max(0, 1 - t * t))))
        t = 2 - u if k in (0, 1) else 1 - u
        y = math.sqrt(max(0, 4 - t * t)) - (0 if k == 0 else 1)
        return max(0, min(1, y))
    variants = {}
    for k in range(6):
        kk = k if k < 4 else 0
        els = []
        for i in range(16):
            foot = round(high(kk, (2 * i + 1) / 32) * 64) / 4
            if foot < 16:
                els.append(element((0, foot, i), (16, 16, i + 1), "stone"))
        write(A / f"models/block/capital/arena_arch_{k}.json", {"parent": "minecraft:block/block", "textures": {"stone": T + "arena_dressed", "particle": T + "arena_dressed"}, "elements": els})
        for way, y in TURN_Y.items():
            variants[f"facing={way},kind={k}"] = {"model": S + f"block/capital/arena_arch_{k}", "y": y} if y else {"model": S + f"block/capital/arena_arch_{k}"}
    write(A / "blockstates/arena_arch.json", {"variants": variants})
    item("arena_arch", "capital/arena_arch_0")


def shapes():
    jar_path = next(p for p in (ROOT / "build/moddev/artifacts").glob("minecraft-patched-*.jar") if "sources" not in p.name)
    with zipfile.ZipFile(jar_path) as jar:
        for base, side, top in (("rampart_coping", "rampart_coping", "rampart_coping_top"), ("royal_slate", "royal_slate", "royal_slate"),
                                ("noble_dressed", "noble_dressed", "noble_dressed"), ("royal_dressed", "royal_dressed", "royal_dressed"),
                                ("arcane_dressed", "arcane_dressed", "arcane_dressed"), ("arcane_tile", "arcane_tile", "arcane_tile"),
                                ("martial_dressed", "martial_dressed_block", "martial_dressed_block"), ("martial_tile", "martial_tile", "martial_tile"),
                                ("cathedral_dressed", "cathedral_dressed", "cathedral_dressed"), ("cathedral_dark", "cathedral_dark", "cathedral_dark"),
                                ("cathedral_slate", "cathedral_slate", "cathedral_slate"), ("temple_dressed", "temple_dressed", "temple_dressed"),
                                ("temple_roof", "temple_roof", "temple_roof"), ("library_dressed", "library_dressed", "library_dressed"),
                                ("library_slate", "library_slate", "library_slate"), ("library_planks", "library_planks", "library_planks"),
                                ("market_dressed", "market_dressed", "market_dressed"), ("market_shingle", "market_shingle", "market_shingle"), ("market_planks", "market_planks", "market_planks"), ("eastmarket_shingle", "eastmarket_shingle", "eastmarket_shingle"),
                                ("bank_dressed", "bank_dressed", "bank_dressed"), ("order_dressed", "order_dressed", "order_dressed"),
                                ("arena_dressed", "arena_dressed", "arena_dressed")):
            full = base
            if base == "martial_dressed":  # connected by position (ashlar below); its shapes wear the jointless stone
                full = base + "_000"
            else:
                plain(base, side, top)
            copied(jar, base + "_slab", "stone_brick_slab", side, top, full)
            copied(jar, base + "_stairs", "stone_brick_stairs", side, top, base)
        plain("royal_gilded", "royal_gilded", "royal_dressed")
        plain("arcane_silvered", "arcane_silvered", "arcane_dressed")
        plain("arcane_crystal", "arcane_crystal", "arcane_crystal")
        plain("martial_banded", "martial_banded", "martial_dressed_block")
        varied(("martial_tile", "martial_tile_slab", "martial_tile_stairs"), "martial_tile", ("b", "c"))
        varied(("cathedral_slate", "cathedral_slate_slab", "cathedral_slate_stairs"), "cathedral_slate", ("b", "c"))
        varied(("market_shingle", "market_shingle_slab", "market_shingle_stairs"), "market_shingle", ("b", "c"))
        varied(("eastmarket_shingle", "eastmarket_shingle_slab", "eastmarket_shingle_stairs"), "eastmarket_shingle", ("b", "c"))
        varied(("temple_roof", "temple_roof_slab", "temple_roof_stairs"), "temple_roof", ("b", "c"))
        varied(("library_slate", "library_slate_slab", "library_slate_stairs"), "library_slate", ("b", "c"))
        plain("order_planks", "order_planks", "order_planks")
        copied(jar, "order_planks_slab", "stone_brick_slab", "order_planks", "order_planks", "order_planks")
        copied(jar, "bank_lead_slab", "stone_brick_slab", "bank_lead", "bank_lead", "bank_lead")
        plain("library_copper", "library_copper", "library_copper")
        copied(jar, "library_copper_slab", "stone_brick_slab", "library_copper", "library_copper", "library_copper")
        plain("temple_planks", "temple_planks", "temple_planks")
        copied(jar, "temple_planks_slab", "stone_brick_slab", "temple_planks", "temple_planks", "temple_planks")
        for fam in ("cathedral", "temple", "library"):
            copied(jar, f"{fam}_dressed_wall", "stone_brick_wall", f"{fam}_dressed", f"{fam}_dressed", f"{fam}_dressed")
            inv = json.loads(jar.read("assets/minecraft/models/block/stone_brick_wall_inventory.json").decode())
            inv["textures"] = {k: T + f"{fam}_dressed" for k in inv["textures"]}
            write(A / f"models/block/capital/{fam}_dressed_wall_inventory.json", inv)
            item(f"{fam}_dressed_wall", f"capital/{fam}_dressed_wall_inventory")
        plain("martial_iron", "martial_iron", "martial_iron")
        plain("martial_panel", "martial_panel", "martial_panel")
        plain("moonwood", "moonwood", "moonwood")
        for leaf in ("moonleaf", "moonleaf_bloom"):  # the guild's trees: leaves seen through, like any tree's
            write(A / f"models/block/capital/{leaf}.json", {"parent": "minecraft:block/cube_all", "render_type": "minecraft:cutout_mipped", "textures": {"all": T + leaf}})
            write(A / f"blockstates/{leaf}.json", {"variants": {"": {"model": S + f"block/capital/{leaf}"}}})
            item(leaf, f"capital/{leaf}")
        state = jar.read("assets/minecraft/blockstates/glass_pane.json").decode()
        for fam, edge in (("royal", "minecraft:block/gold_block"), ("arcane", "minecraft:block/iron_block"), ("martial", T + "martial_iron")):  # the pane's edge: its cames' metal
            for ref in sorted(set(re.findall(r'"minecraft:block/(glass_pane_[a-z_]+)"', state))):
                model = json.loads(jar.read(f"assets/minecraft/models/block/{ref}.json").decode())
                model["textures"] = {k: T + f"{fam}_leaded" if k == "pane" else edge for k in model["textures"]}
                model["render_type"] = "minecraft:translucent"
                write(A / f"models/block/capital/{ref.replace('glass_pane', f'{fam}_leaded_pane', 1)}.json", model)
            write(A / f"blockstates/{fam}_leaded_pane.json", json.loads(state.replace('"minecraft:block/glass_pane', f'"{S}block/capital/{fam}_leaded_pane')))
            write(A / f"models/item/{fam}_leaded_pane.json", {"parent": "minecraft:item/generated", "textures": {"layer0": T + f"{fam}_leaded"}})
            write(A / f"items/{fam}_leaded_pane.json", {"model": {"type": "minecraft:model", "model": S + f"item/{fam}_leaded_pane"}})
            cut = "martial_dressed_block" if fam == "martial" else f"{fam}_dressed"
            copied(jar, f"{fam}_dressed_wall", "stone_brick_wall", cut, cut, f"{fam}_dressed")
            inv = json.loads(jar.read("assets/minecraft/models/block/stone_brick_wall_inventory.json").decode())
            inv["textures"] = {k: T + cut for k in inv["textures"]}
            write(A / f"models/block/capital/{fam}_dressed_wall_inventory.json", inv)
            item(f"{fam}_dressed_wall", f"capital/{fam}_dressed_wall_inventory")


def data():
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update({f"block.mechanical.{k}": v for k, v in NAMES.items()})
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    for block in NAMES:
        entry = {"type": "minecraft:item", "name": S + block}
        if block.endswith("_slab"):
            entry["modifier"] = [{"type": "minecraft:set_count", "count": 2, "condition": {
                "type": "minecraft:match_block", "blocks": S + block, "state": {"type": "double"}}}, {"type": "minecraft:explosion_decay"}]
            pool = {"rolls": 1, "entries": [entry]}
        else:
            pool = {"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [entry]}
        write(D / f"mechanical/loot_table/blocks/{block}.json",
              {"type": "minecraft:block", "pools": [pool], "random_sequence": f"mechanical:blocks/{block}"})

    def tag(rel, values):
        file = D / rel
        old = json.loads(file.read_text(encoding="utf-8")) if file.exists() else {"values": []}
        new = [v for v in values if v not in old["values"]]
        if new:
            old["values"] += new
            write(file, old)
    tag("minecraft/tags/block/mineable/pickaxe.json", [S + b for b in NAMES if b not in ("capital_pennant", "capital_banner", "capital_gate_winch", "martial_panel", "cathedral_gravel", "cathedral_earth", "temple_gravel", "temple_earth", "temple_litter", "temple_moss", "temple_raked", "library_gravel", "arena_sand") + TEMPLE_WOOD + LIBRARY_WOOD + MARKET_WOOD + BANK_WOOD + ORDER_WOOD and not b.startswith("moon")])
    tag("minecraft/tags/block/mineable/shovel.json", [S + "cathedral_gravel", S + "cathedral_earth", S + "temple_gravel", S + "temple_earth", S + "temple_litter", S + "temple_moss", S + "temple_raked", S + "library_gravel", S + "arena_sand"])
    tag("minecraft/tags/block/dirt.json", [S + "cathedral_earth", S + "temple_earth", S + "temple_litter", S + "temple_moss"])  # plants stand on it
    tag("minecraft/tags/block/supports_vegetation.json", [S + "cathedral_earth", S + "temple_earth", S + "temple_litter", S + "temple_moss"])
    tag("minecraft/tags/block/leaves.json", [S + "moonleaf", S + "moonleaf_bloom"])
    tag("minecraft/tags/block/mineable/hoe.json", [S + "moonleaf", S + "moonleaf_bloom"])
    tag("minecraft/tags/block/mineable/axe.json", [S + "capital_gate_winch", S + "moonwood", S + "martial_panel"] + [S + b for b in TEMPLE_WOOD + LIBRARY_WOOD + MARKET_WOOD + BANK_WOOD + ORDER_WOOD])
    tag("minecraft/tags/block/walls.json", [S + b for b in NAMES if b.endswith("_wall")])
    tag("minecraft/tags/item/walls.json", [S + b for b in NAMES if b.endswith("_wall")])
    tag("minecraft/tags/block/stairs.json", [S + b for b in NAMES if b.endswith("_stairs")])
    tag("minecraft/tags/block/slabs.json", [S + b for b in NAMES if b.endswith("_slab")])
    tag("minecraft/tags/item/stairs.json", [S + b for b in NAMES if b.endswith("_stairs")])
    tag("minecraft/tags/item/slabs.json", [S + b for b in NAMES if b.endswith("_slab")])


if __name__ == "__main__":
    ashlar()
    ashlar("rampart_ashlar_weathered")
    ashlar("rampart_ashlar_mossy")
    ashlar("noble_ashlar", "noble_ashlar")
    ashlar("royal_ashlar", "royal_ashlar")
    ashlar("arcane_ashlar", "arcane_ashlar")
    ashlar("martial_rubble", "martial_rubble")
    ashlar("martial_dressed", "martial_dressed")
    ashlar("cathedral_ashlar", "cathedral_ashlar")
    cathedral()
    temple()
    library()
    kinds("slum_boards", None)     # the slum's weathered, boarded-up and tarred boards
    kinds("square_paving", None)   # the Great Square's inlay: kind 0 pale limestone, 1 dark setts, 2 red sandstone
    square_stone()
    market()
    bank()
    order()
    arena()
    pennant()
    banner()
    brazier()
    merlon()
    arrow_loop()
    window()
    window_lit()
    sconce()
    portcullis()
    gate_winch()
    corbel()
    shapes()
    for b in PAVINGS:
        paving(b)
    for b in PAVINGS[:6]:   # fan setts and cobbles
        paving_slab(b)
    data()
