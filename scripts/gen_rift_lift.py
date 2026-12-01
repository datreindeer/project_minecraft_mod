"""The Rift's chain lift (rift/RiftLift): the cage's model and skin (client/RiftLiftGeometry.java), the Chain Winch
block that works it, lang. Run after gen_rift_blocks.py. Run: python scripts/gen_rift_lift.py
"""
import json

import rift_creature_art as art
from box_paint import Model, java_method, lit, pack, paint, write_java
from gen_rift_monsters import A, D, ROOT, write

SIZE = (256, 256)
M = "mechanical:"


def cage(m):
    """An iron cage a block and a half across: a plated floor, four spiked posts, rails on three sides, a yoke over the
    rider's head and the great chain running up from it. Open to the south and north alike: he is held by the lift."""
    m.part("cage", None, (0, 0, 0))
    m.box("cage", "warplate", -12, -3, -12, 24, 3, 24)
    for x in (-12, 10):
        for z in (-12, 10):
            m.box("cage", "iron", x, -42, z, 2, 39, 2)
            m.box("cage", "spike", x, -46, z, 2, 4, 2)
            m.box("cage", "gold", x - 0.5 if x < 0 else x, -24, z - 0.5 if z < 0 else z, 2, 2, 2)
    for x in (-12, 11):  # side rails
        m.box("cage", "iron", x, -18, -10, 1, 2, 20)
        m.box("cage", "iron", x, -41, -10, 1, 2, 20)
    for z in (-12, 11):  # the top frame
        m.box("cage", "iron", -10, -41, z, 20, 2, 1)
    for z in (-1, 0):  # the yoke
        m.box("cage", "warplate", -11, -45, z - 0.5, 22, 3, 2)
    m.box("cage", "warplate", -3, -49, -3, 6, 4, 6)
    m.box("cage", "orb", -1.5, -41.9, -1.5, 3, 3, 3)  # the ember lamp under the yoke
    m.part("chain", "cage", (0, -49 - 40 * 3, 0))
    art.link_chain(m, "chain", 40, size=4)


def geometry():
    uv = None

    def colour(m, q):
        c, shines = art.material(m, q)
        if c is None:
            return None
        return tuple(c) if shines else lit(tuple(c), q, -48.0, 0.0)

    model = Model("lift", SIZE, 1, colour)
    cage(model)
    uv = pack(model.parts, *SIZE)
    write_java(ROOT / "src/main/java/com/mechanical/client/RiftLiftGeometry.java", "com.mechanical.client",
               "RiftLiftGeometry", "scripts/gen_rift_lift.py", [java_method("cage", model.parts, uv, SIZE)])
    paint(model.parts, uv, SIZE).save(A / "textures/entity/rift_lift.png")


def winch():
    def box(frm, to, tex):
        return {"from": frm, "to": to, "faces": {f: {"texture": "#" + tex} for f in
                                                 ("north", "south", "east", "west", "up", "down")}}

    write(A / "models/block/rift_chain_winch.json", {
        "parent": "minecraft:block/block",
        "textures": {"base": M + "block/rift/trim", "iron": M + "block/rift/iron", "drum": M + "block/rift/chain_block",
                     "gilt": M + "block/rift/gilt", "particle": M + "block/rift/iron"},
        "elements": [box([0, 0, 0], [16, 4, 16], "base"), box([2, 4, 2], [14, 6, 14], "iron"),
                     box([1, 6, 5], [4, 14, 11], "iron"), box([12, 6, 5], [15, 14, 11], "iron"),
                     box([4, 8, 4], [12, 13, 12], "drum"), box([15, 10, 7], [16, 12, 9], "gilt"),
                     box([7, 13, 7], [9, 16, 9], "gilt")]})
    write(A / "blockstates/rift_chain_winch.json", {"variants": {"": {"model": M + "block/rift_chain_winch"}}})
    write(A / "items/rift_chain_winch.json", {"model": {"type": "minecraft:model", "model": M + "block/rift_chain_winch"}})


LANG = {
    "block.mechanical.rift_chain_winch": "Chain Winch",
    "entity.mechanical.rift_lift": "Chain Lift",
    "message.mechanical.rift.lift_ride": "Hold fast: there is no stepping off until the cage is down",
    "message.mechanical.rift.lift_slack": "The chain hangs slack. It can only be loosed from above",
    "message.mechanical.rift.lift_freed": "You knock out the pin. Far below, iron begins to move: the lift runs for your tribe now",
}


def lang():
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


if __name__ == "__main__":
    geometry()
    winch()
    lang()
    print("rift lift ok")
