"""The Fisherman's Landing's texts (docs/fisherman-plan.md): the family's names, their talk and the fisherman's quests.
Merges into en_us.json. Run: python scripts/gen_fisher.py
"""
import json
from pathlib import Path

LANG = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/lang/en_us.json"

KEYS = {
    "entity.mechanical.fisher_folk": "Fisher Folk",
    "entity.mechanical.fisher_folk.0": "Torsten the Fisherman",
    "entity.mechanical.fisher_folk.1": "Signe",
    "entity.mechanical.fisher_folk.2": "Lill",
}

lang = json.loads(LANG.read_text(encoding="utf-8"))
lang.update(KEYS)
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")
print(len(KEYS), "keys")
