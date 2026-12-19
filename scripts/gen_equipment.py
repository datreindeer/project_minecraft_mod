"""Accessory slots in the player inventory (com.mechanical.equipment: Equipment, Accessory, PackMenu, Quiver, CloakItem;
docs/ages/01-stone-age.md "Utrustning").

- item tags mechanical:equipment/<slot> = what each slot takes: cloak (Otter Fur Cape, Ermine Mantle, Glider Cloak),
  back (Leather Satchel, Steel-Frame Pack), hip (Quiver, Leather Pouch, Rune Pouch; two Hip slots, at most one quiver and one rune pouch), neck (Gold/Silver Necklace), ring (Gold/Silver Ring), charm (Bone Charm)
- the cloaks stay in #minecraft:chest_armor: that tag is what makes them enchantable like a chest piece (Protection,
  Thorns, Unbreaking, Mending), and Equipment applies those enchantments from the Cloak slot
- Quiver: item model + definition, lang. Sewn at the Leatherworking Bench (LeatherworkingRecipes, Java)
- Leather Pouch (replaces vanilla's Bundle, whose recipes gen_age_recipes.py turns off): item model + definition, lang,
  crafting recipe Cordage over Leather (vanilla's bundle shape: string over leather)
- Rune Pouch (equipment.RunePouch): item model + definition, lang, crafting recipe string over Arcane Dust over Leather
- lang: the B key, slot names for the "Worn in the ... slot" tooltip, the message when nothing is worn to open
Textures: scripts/gen_equipment_textures.py. Advancements (worn_satchel, quiver, worn_cloak): scripts/gen_advancements.py.
Generator order: ... gen_pots.py, gen_equipment.py, gen_block_items.py, gen_unlocks.py, gen_advancements.py, gen_registry.py.
Run: python scripts/gen_equipment.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
M = "mechanical:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tag_add(path, *values):
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    old["values"] += [v for v in values if v not in old["values"]]
    w(path, old)


SLOTS = {
    "cloak": [M + "otter_fur_cape", M + "ermine_mantle", M + "glider_cloak", M + "elkwight_cloak",  # Elkwight Cloak: gen_elkwight.py
              M + "town_tabard",  # the mayor's reward (gen_town_rewards.py)
              M + "fine_wool_cloak",  # a temperate town weaver's (gen_town_goods.py)
              M + "guild_cloak_magic", M + "guild_cloak_archery", M + "guild_cloak_melee",
              "#mechanical:ritual_uniques/cloak"],  # the ritual uniques: gen_ritual_items.py; a town guild's Master (gen_town_guild.py)
    "neck": [M + "gold_necklace", M + "silver_necklace", M + "electrum_necklace",  # Jewelry (gen_p8smith.py)
             M + "waystone_amulet",  # trial 5 of the Watchers (gen_stone_watchers.py)
             M + "beaded_necklace",  # a savanna town's (gen_town_goods.py)
             M + "watch_badge", "#mechanical:ritual_uniques/neck"],  # a town watch's (gen_town_quests.py)
    "back": [M + "leather_satchel", M + "steel_frame_pack"],
    "ring": [M + "gold_ring", M + "silver_ring", M + "electrum_ring", M + "town_signet", "#mechanical:ritual_uniques/ring"],  # Town Signet: gen_town_rewards.py
    "hip": [M + "quiver", M + "leather_pouch", M + "rune_pouch"],
    "charm": [M + "bone_charm", M + "fern_flower_charm", M + "atlas_charm", M + "sprite_glass", M + "snuffed_wardens_lantern", M + "wardens_lantern",
              M + "guild_badge_magic", M + "guild_badge_archery", M + "guild_badge_melee", "#mechanical:ritual_uniques/charm"],  # a town guild's Journeyman (gen_town_guild.py)  # Sprite Glass: gen_oak_gifts.py; the Elkwight's Bone Charm (gen_elkwight.py), the Fern Flower Charm (gen_flora.py), the Atlas Charm (gen_magic_goods.py), the Warden's Lantern (gen_ward_curse.py)
}
for slot, items in SLOTS.items():
    w(D / f"mechanical/tags/item/equipment/{slot}.json", {"values": items})
tag_add(D / "minecraft/tags/item/chest_armor.json", *SLOTS["cloak"])

# ---------------------------------------------------------------- quiver
w(A / "models/item/quiver.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/quiver"}})
w(A / "items/quiver.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/quiver"}})

# ---------------------------------------------------------------- leather pouch
w(A / "models/item/leather_pouch.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/leather_pouch"}})
w(A / "items/leather_pouch.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/leather_pouch"}})
w(D / "mechanical/recipe/leather_pouch.json", {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": ["C", "L"],
                                               "key": {"C": M + "cordage", "L": "minecraft:leather"}, "result": {"id": M + "leather_pouch"}})

# ---------------------------------------------------------------- rune pouch
w(A / "models/item/rune_pouch.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/rune_pouch"}})
w(A / "items/rune_pouch.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/rune_pouch"}})
w(D / "mechanical/recipe/rune_pouch.json", {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": ["S", "A", "L"],
                                            "key": {"S": "minecraft:string", "A": M + "arcane_dust", "L": "minecraft:leather"}, "result": {"id": M + "rune_pouch"}})

# ---------------------------------------------------------------- lang
lang = {
    "item.mechanical.quiver": "Quiver",
    "item.mechanical.leather_pouch": "Leather Pouch",
    "item.mechanical.rune_pouch": "Rune Pouch",
    "key.mechanical.open_pack": "Open Satchel, Pouch & Quiver",
    "message.mechanical.nothing_to_open": "Nothing to open: wear a Leather Satchel (Back slot), or a Leather Pouch, Rune Pouch or Quiver (Hip slots)",
    "container.mechanical.belt": "Belt",
    "tooltip.mechanical.worn_in": "Worn in the %s slot",
    "slot.mechanical.cloak": "Cloak",
    "slot.mechanical.neck": "Neck",
    "slot.mechanical.back": "Back",
    "slot.mechanical.ring": "Ring",
    "slot.mechanical.hip": "Hip",
    "slot.mechanical.charm": "Charm",
}
lang_path = A / "lang/en_us.json"
full = json.loads(lang_path.read_text(encoding="utf-8"))
full.update(lang)
lang_path.write_text(json.dumps(full, indent=2) + "\n", encoding="utf-8")
print(f"equipment: {len(SLOTS)} slot tags, quiver, leather pouch, {len(lang)} lang keys")
