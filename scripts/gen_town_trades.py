"""The town's seven craftsmen (village/TownProfessions.java, docs/ages/03-iron-age.md "Stadens hantverkare"): their trades
(data/mechanical/villager_trade/<id>/<level>/town_<n>.json, tags data/mechanical/tags/villager_trade/<id>/level_<n>.json,
trade sets data/mechanical/trade_set/<id>/level_<n>.json), the job-site POI tag, the job-site blocks' recipes, loot tables
and mineable tags, and the lang lines. Models: gen_town_jobsite_models.py; clothes: gen_town_profession_textures.py.

Every trade is goods for coins (docs/traders-plan.md A), priced in copper as in gen_bronze.py: under 10 copper stays copper,
more is paid in Silver Coins (rounded), (G, n) is n Gold Coins. Only the Moneychanger changes coins for coins (with a fee).
Levels 1-4 offer two of their three trades (villagers of one trade differ), Master (5) shows all its special stock.
Generator order: after gen_p8smith (jewelry items), before gen_block_items and gen_unlocks. Run: python scripts/gen_town_trades.py"""
import json
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
JAR = ROOT / "build/moddev/artifacts/minecraft-patched-26.3.0.95.jar"
M, V = "mechanical:", "minecraft:"
C, SILVER, GOLD = M + "copper_coin", M + "silver_coin", M + "gold_coin"
COINS = (C, SILVER, GOLD)
G = "gold"  # a price in gold coins: (G, n)


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def jewel(item, gem):
    """A piece of jewellery set with a Flawless gem (Jewelry.JEWEL)."""
    return {"id": M + item, "components": {"mechanical:jewel": {"gem": gem, "flawless": True}}}


# profession: {level: [(wants, wants_count, gives, gives_count, max_uses, xp)]}; a dict as gives is a full item stack
TRADES = {
    "baker": {
        1: [(V + "wheat", 20, C, 2, 12, 2), (C, 2, V + "bread", 3, 16, 1), (C, 2, M + "flatbread", 4, 16, 1)],
        2: [(M + "flour", 8, C, 3, 16, 10), (V + "egg", 12, C, 2, 16, 10), (C, 3, M + "oatcakes", 4, 12, 5)],
        3: [(V + "sugar", 10, C, 4, 16, 20), (C, 6, M + "honey_cake", 2, 12, 10), (C, 5, M + "apple_pie", 1, 12, 10)],
        4: [(M + "fine_flour", 8, C, 6, 16, 30), (C, 12, M + "gingerbread", 4, 12, 15), (C, 6, M + "plum_pie", 1, 12, 15)],
        5: [(C, 20, V + "cake", 1, 6, 30), (C, 12, M + "pear_pie", 2, 12, 30), (M + "cinnamon_bark", 4, C, 20, 12, 30)],
    },
    "innkeeper": {
        1: [(M + "barley_grain", 20, C, 2, 12, 2), (C, 3, M + "ale", 2, 16, 1), (C, 3, M + "stew", 1, 16, 1)],
        2: [(M + "crab_apple", 12, C, 2, 16, 10), (C, 4, M + "cider", 2, 12, 5), (C, 3, M + "sausage", 3, 16, 5)],
        3: [(M + "hop_cones", 12, C, 4, 16, 20), (C, 6, M + "cheese", 2, 12, 10), (C, 8, M + "roast_with_herbs", 1, 12, 10)],
        4: [(M + "grapes", 16, C, 6, 16, 30), (C, 12, M + "wine", 1, 12, 15), (C, 30, M + "cloth_bed", 1, 4, 15)],
        5: [(M + "salt", 8, C, 20, 12, 30), (C, 15, M + "peppered_steak", 2, 12, 30), (C, 30, M + "wine", 3, 8, 30)],
    },
    "herbalist": {
        1: [(M + "yarrow_leaves", 12, C, 2, 16, 2), (M + "chamomile_flowers", 12, C, 2, 16, 2), (C, 2, M + "herbal_tea", 1, 12, 1)],
        2: [(M + "mint_leaves", 12, C, 3, 16, 10), (M + "sage_leaves", 10, C, 3, 16, 10), (C, 6, M + "snakebite_poultice", 1, 8, 5)],
        3: [(M + "meadowsweet_flowers", 10, C, 4, 16, 20), (C, 10, M + "marmot_salve", 1, 6, 10), (C, 6, M + "herb_salt", 4, 12, 10)],
        4: [(M + "rosemary_sprigs", 10, C, 6, 16, 30), (C, 12, M + "castoreum_salve", 1, 6, 15), (C, 5, M + "tea", 1, 12, 15)],
        5: [(C, 30, M + "night_eye_salve", 1, 4, 30), (C, 40, M + "frost_lily_tea", 1, 4, 30), (M + "morel", 4, C, 20, 12, 30)],
    },
    "beekeeper": {
        1: [(V + "dandelion", 12, C, 2, 16, 2), (C, 3, M + "wild_honey", 2, 16, 1), (C, 3, V + "honeycomb", 3, 16, 1)],
        2: [(V + "glass_bottle", 6, C, 2, 16, 10), (C, 4, V + "honey_bottle", 1, 12, 5), (C, 4, V + "candle", 2, 12, 5)],
        3: [(M + "straw", 16, C, 3, 16, 20), (C, 6, M + "honey_cake", 2, 12, 10), (C, 10, V + "yellow_candle", 4, 12, 10)],
        4: [(V + "cornflower", 10, C, 4, 16, 30), (C, 16, V + "honey_block", 1, 8, 15), (C, 12, V + "honeycomb_block", 2, 8, 15)],
        5: [(G, 1, V + "beehive", 1, 3, 30), (C, 20, V + "honey_bottle", 6, 8, 30), (V + "allium", 8, C, 10, 12, 30)],
    },
    "moneychanger": {  # changing coins costs a fee: 12 copper for a silver, a silver back gives 9 copper
        1: [(C, 12, SILVER, 1, 16, 2), (SILVER, 1, C, 9, 16, 1), (M + "silver_nugget", 6, C, 5, 16, 2)],
        2: [(M + "amber", 1, C, 10, 8, 10), (C, 15, M + "coin_purse", 1, 4, 5), (M + "lead_ingot", 4, C, 6, 12, 10)],
        3: [(SILVER, 12, GOLD, 1, 12, 20), (GOLD, 1, SILVER, 9, 12, 10), (M + "silver_ingot", 1, SILVER, 3, 12, 20)],
        4: [(V + "gold_ingot", 1, GOLD, 3, 12, 30), (V + "gold_nugget", 3, GOLD, 1, 12, 30), (M + "ruby", 1, SILVER, 4, 8, 15)],
        5: [(G, 2, M + "flawless_sapphire", 1, 2, 30), (G, 2, M + "flawless_ruby", 1, 2, 30), (V + "diamond", 1, GOLD, 2, 6, 30),
            (V + "emerald", 1, GOLD, 1, 6, 30)],
    },
    "goldsmith": {
        1: [(M + "silver_nugget", 4, C, 4, 16, 2), (M + "rough_garnet", 2, C, 6, 12, 2), (C, 20, M + "silver_ring", 1, 6, 1)],
        2: [(M + "rough_amber", 2, C, 6, 12, 10), (C, 20, M + "silver_chain", 1, 6, 5), (C, 30, M + "silver_ring_blank", 2, 6, 5)],
        3: [(M + "silver_ingot", 1, SILVER, 3, 12, 20), (G, 1, M + "gold_ring", 1, 4, 10), (C, 40, M + "silver_necklace", 1, 4, 10)],
        4: [(V + "gold_ingot", 1, GOLD, 3, 12, 30), (G, 1, M + "gold_chain", 1, 4, 15), (C, 60, M + "electrum_ring", 1, 4, 15)],
        5: [(G, 4, jewel("gold_ring", "ruby"), 1, 2, 30), (G, 6, jewel("gold_necklace", "sapphire"), 1, 1, 30),
            (G, 2, M + "electrum_necklace", 1, 2, 30)],
    },
    "minstrel": {
        1: [(M + "sinew", 6, C, 2, 16, 2), (M + "horn", 2, C, 3, 12, 2), (C, 5, M + "bone_flute", 1, 8, 1)],
        2: [(V + "feather", 12, C, 2, 16, 10), (C, 8, M + "signal_horn", 1, 6, 5), (C, 12, V + "note_block", 1, 8, 5)],
        3: [(M + "swan_quill", 2, C, 6, 12, 20), (C, 40, V + "music_disc_cat", 1, 2, 10), (C, 40, V + "music_disc_13", 1, 2, 10)],
        4: [(M + "nacken_string", 1, C, 30, 4, 30), (C, 50, V + "music_disc_mellohi", 1, 2, 15), (C, 50, V + "music_disc_far", 1, 2, 15)],
        5: [(G, 1, V + "jukebox", 1, 2, 30), (G, 2, V + "music_disc_otherside", 1, 1, 30), (G, 2, V + "music_disc_wait", 1, 1, 30)],
    },
}

# job-site blocks: profession -> (block id, name, mineable tool, recipe pattern, key)
BLOCKS = {
    "baker": ("bread_oven", "Bread Oven", "pickaxe", ["BBB", "B B", "SPS"],
              {"B": M + "fire_brick", "S": V + "stone_bricks", "P": M + "iron_plate"}),
    "innkeeper": ("ale_keg", "Ale Keg", "axe", ["WIW", "W T", "WIW"],
                  {"W": "#minecraft:planks", "I": M + "iron_plate", "T": V + "stick"}),
    "herbalist": ("herb_table", "Herb Table", "axe", ["YJS", "WWW", "W W"],
                  {"Y": M + "yarrow_leaves", "J": M + "storage_jar", "S": M + "sage_leaves", "W": "#minecraft:planks"}),
    "beekeeper": ("apiary_bench", "Apiary Bench", "axe", ["SHS", "WWW", "W W"],
                  {"S": M + "straw", "H": V + "honeycomb", "W": "#minecraft:planks"}),
    "moneychanger": ("counting_table", "Counting Table", "axe", ["ICI", "LWL", "W W"],
                     {"I": M + "iron_plate", "C": M + "silver_coin", "L": M + "linen_cloth", "W": "#minecraft:planks"}),
    "goldsmith": ("goldsmiths_bench", "Goldsmith's Bench", "axe", ["FAG", "WWW", "W W"],
                  {"F": M + "fire_brick", "A": M + "wrought_iron_ingot", "G": V + "gold_ingot", "W": "#minecraft:planks"}),
    "minstrel": ("music_stand", "Music Stand", "axe", ["SBS", " R ", "R R"],
                 {"S": "#minecraft:wooden_slabs", "B": V + "book", "R": V + "stick"}),
}
NAMES = {"baker": "Baker", "innkeeper": "Innkeeper", "herbalist": "Herbalist", "beekeeper": "Beekeeper",
         "moneychanger": "Moneychanger", "goldsmith": "Goldsmith", "minstrel": "Minstrel"}


def coin(item, n):
    """A coin side: copper under 10 stays copper, more is silver (rounded); (G, n) is gold; silver/gold given as is."""
    if item == G:
        return GOLD, n
    if item == C and n >= 10:
        return SILVER, max(1, round(n / 10))
    return item, n


def sides(wi, wn, gi, gn):
    """Both coin sides of a trade; a change of coins (Moneychanger) keeps its exact copper."""
    if wi in COINS and item_id(gi) in COINS:
        return (wi, wn), (gi, gn)
    return coin(wi, wn), coin(gi, gn)


def stack(item, n):
    out = dict(item) if isinstance(item, dict) else {"id": item}
    if n > 1:
        out["count"] = n
    return out


def item_id(item):
    return item["id"] if isinstance(item, dict) else item


def tag_add(path, *values):
    tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    tag["values"] += [v for v in values if v not in tag["values"]]
    w(path, tag)


def main():
    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    vanilla = {Path(n).stem for n in zipfile.ZipFile(JAR).namelist() if n.startswith("assets/minecraft/items/") and n.endswith(".json")}
    mod_blocks = {b[0] for b in BLOCKS.values()}

    def known(item):
        ns, path = item.split(":")
        return path in vanilla if ns == "minecraft" else (f"item.mechanical.{path}" in lang or f"block.mechanical.{path}" in lang
                                                          or path in ("copper_coin", "silver_coin", "gold_coin") or path in mod_blocks)

    assert set(TRADES) == set(BLOCKS) == set(NAMES)
    for prof, levels in TRADES.items():
        assert sorted(levels) == [1, 2, 3, 4, 5], prof
        for lvl, trades in levels.items():
            assert len(trades) >= 3 or lvl == 5, (prof, lvl)
            for i, (wi, wn, gi, gn, uses, xp) in enumerate(trades):
                (wi, wn), (gi, gn) = sides(wi, wn, gi, gn)
                # goods for coins, never goods for goods; coins for coins only at the Moneychanger, and never at a gain
                assert (wi in COINS) or (item_id(gi) in COINS), (prof, lvl, i)
                if wi in COINS and item_id(gi) in COINS:
                    assert prof == "moneychanger", (prof, lvl, i)
                    value = {C: 1, SILVER: 10, GOLD: 100}
                    assert value[wi] * wn > value[gi] * gn, ("change must cost a fee", prof, lvl, i)
                for item in (wi, item_id(gi)):
                    assert known(item), f"unknown item {item}"  # a typo makes the trade fail to load silently
                assert 0 < wn <= 64 and 0 < gn <= 64 and uses > 0, (prof, lvl, i)

    out_trades = D / "mechanical/villager_trade"
    for prof, levels in TRADES.items():
        for old in (out_trades / prof).glob("*/*.json"):
            old.unlink()
        for lvl, trades in levels.items():
            ids = []
            for i, (wi, wn, gi, gn, uses, xp) in enumerate(trades):
                (wi, wn), (gi, gn) = sides(wi, wn, gi, gn)
                name = f"{prof}/{lvl}/town_{i}"
                w(out_trades / f"{name}.json", {"wants": stack(wi, wn), "gives": stack(gi, gn), "max_uses": uses, "xp": xp,
                                                "reputation_discount": 0.05})
                ids.append(M + name)
            w(D / f"mechanical/tags/villager_trade/{prof}/level_{lvl}.json", {"values": ids})
            w(D / f"mechanical/trade_set/{prof}/level_{lvl}.json", {"amount": len(ids) if lvl == 5 else 2,
                "random_sequence": f"mechanical:trade_set/{prof}/level_{lvl}", "trades": f"#mechanical:{prof}/level_{lvl}"})
        lang[f"entity.mechanical.villager.{prof}"] = NAMES[prof]

    # job sites: a villager without a job may take one (added to vanilla's tag, not replacing it)
    tag_add(D / "minecraft/tags/point_of_interest_type/acquirable_job_site.json", *[M + b[0] for b in BLOCKS.values()])
    for prof, (block, name, tool, pattern, key) in BLOCKS.items():
        for k in key.values():
            assert k.startswith("#") or known(k), k
        lang[f"block.mechanical.{block}"] = name
        tag_add(D / f"minecraft/tags/block/mineable/{tool}.json", M + block)
        w(D / f"mechanical/loot_table/blocks/{block}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "condition": {"type": "minecraft:survives_explosion"},"entries": [{"type": "minecraft:item", "name": M + block}]}],
            "random_sequence": f"mechanical:blocks/{block}"})
        w(D / f"mechanical/recipe/{block}.json", {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": pattern,
                                                  "key": key, "result": {"id": M + block}})
    # the town's Storage Barrel (village/StorageBarrel.java): the vanilla barrel without its fisherman's job site, so a town
    # stocked with barrels keeps its trades; it looks like the vanilla one and swaps for it either way
    sb = "storage_barrel"
    lang[f"block.mechanical.{sb}"] = "Storage Barrel"
    tag_add(D / "minecraft/tags/block/mineable/axe.json", M + sb)
    w(D / f"mechanical/loot_table/blocks/{sb}.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": M + sb}]}],
        "random_sequence": f"mechanical:blocks/{sb}"})
    for name, frm, to in ((sb, V + "barrel", M + sb), ("barrel_from_storage_barrel", M + sb, V + "barrel")):
        w(D / f"mechanical/recipe/{name}.json", {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [frm], "result": {"id": to}})
    turns = {"down": {"x": 180}, "east": {"x": 90, "y": 90}, "north": {"x": 90}, "south": {"x": 90, "y": 180}, "up": {}, "west": {"x": 90, "y": 270}}
    w(A / f"blockstates/{sb}.json", {"variants": {f"facing={f},open={str(o).lower()}": {"model": "minecraft:block/barrel" + ("_open" if o else ""), **r}
                                                  for f, r in turns.items() for o in (False, True)}})
    w(A / f"items/{sb}.json", {"model": {"type": "minecraft:model", "model": "minecraft:block/barrel"}})
    w(lang_path, lang)
    print("town trades:", ", ".join(f"{p} ({sum(len(t) for t in l.values())})" for p, l in TRADES.items()))


if __name__ == "__main__":
    main()
