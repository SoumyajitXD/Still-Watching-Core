"""Audit the standalone campaign's shipped references against the pinned 1.20.1 client JAR."""

import argparse
import json
from collections import Counter
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources"
NATIVE = "stillwatchingcore"
SLOTS = {"head", "chest", "legs", "feet", "mainhand", "offhand"}
ACTIONS = {"anvil_use", "villager_trade", "sleep_in_bed", "block_interact"}
SELECTORS = {
    "inventory_count": {"item", "items", "item_tag", "potion", "min_enchant_level", "consume"},
    "equipment": {"item", "items", "item_tag", "slot", "equipment_slots"},
    "craft_item": {"item", "items", "item_tag"},
    "smelt_item": {"item", "items", "item_tag", "any_item"},
    "kill_entity": {"entity", "entities", "entity_tag", "hostile_policy", "night_only", "dimension"},
    "visit_dimension": {"dimension"},
    "advancement": {"advancement"},
    "place_block": {"block", "block_tag", "dimension"},
    "break_block": {"block", "block_tag", "dimension"},
    "interact_action": {"action", "block", "block_tag"},
    "survive": {"duration_ticks", "dimension", "night_only"},
}
REFERENCE_KEYS = {
    "item": "item", "item_tag": "item_tag", "block": "block", "block_tag": "block_tag",
    "entity": "entity", "entity_tag": "entity_tag", "advancement": "advancement",
    "dimension": "dimension", "potion": "potion",
}
TAG_PATH = {"item_tag": "items", "block_tag": "blocks", "entity_tag": "entity_types"}
# The five potion variants currently used are each registered in Minecraft 1.20.1 Potions.
POTIONS = {"fire_resistance", "healing", "night_vision", "slow_falling", "swiftness"}


def audit(vanilla_jar):
    counts = Counter()
    errors = []
    with ZipFile(vanilla_jar) as archive:
        entries = set(archive.namelist())
        language = json.loads(archive.read("assets/minecraft/lang/en_us.json"))

    def check(kind, value, owner, active_tags=()):
        counts[kind] += 1
        if not isinstance(value, str) or value.count(":") != 1:
            errors.append(f"{owner}: malformed {kind} {value!r}")
            return
        namespace, identifier = value.split(":")
        tag_folder = TAG_PATH.get(kind)
        if tag_folder:
            tag = f"data/{namespace}/tags/{tag_folder}/{identifier}.json"
            local_tag = ROOT / tag
            if value in active_tags:
                errors.append(f"{owner}: recursive tag {value}")
                return
            if local_tag.is_file():
                nested_kind = kind.removesuffix("_tag")
                for member in json.loads(local_tag.read_text(encoding="utf-8"))["values"]:
                    if isinstance(member, dict):
                        if not member.get("required", True):
                            continue
                        member = member["id"]
                    if member.startswith("#"):
                        check(kind, member[1:], owner, active_tags + (value,))
                    else:
                        check(nested_kind, member, owner)
                return
            found = namespace == "minecraft" and tag in entries
        elif namespace != "minecraft":
            found = False
        else:
            found = {
                "item": f"assets/minecraft/models/item/{identifier}.json" in entries,
                "block": f"assets/minecraft/blockstates/{identifier}.json" in entries,
                "entity": f"entity.minecraft.{identifier}" in language,
                "advancement": f"data/minecraft/advancements/{identifier}.json" in entries,
                "potion": identifier in POTIONS,
                "dimension": identifier in {"overworld", "the_nether", "the_end"},
            }[kind]
        if not found:
            errors.append(f"{owner}: unresolved {kind} {value}")

    def check_objective(quest, objective):
        owner = quest["id"] + "/" + objective["id"]
        objective_type = objective["type"].removeprefix(NATIVE + ":")
        counts["objectives"] += 1
        allowed = SELECTORS.get(objective_type)
        if allowed is None:
            errors.append(f"{owner}: unsupported objective type {objective_type}")
            return
        unknown = set(objective) - allowed - {"id", "type", "label", "count", "target"}
        if unknown:
            errors.append(f"{owner}: ignored detector selectors {sorted(unknown)}")
        quantities = [objective[key] for key in ("count", "target", "duration_ticks") if key in objective]
        if len(quantities) > 1 or any(type(n) is not int or not 1 <= n <= 1_000_000 for n in quantities):
            errors.append(f"{owner}: invalid quantity {quantities}")
        if objective_type in {"equipment", "visit_dimension", "advancement"} and quantities not in ([], [1]):
            errors.append(f"{owner}: boolean detector must use a target of one")
        for field, kind in REFERENCE_KEYS.items():
            if field in objective:
                check(kind, objective[field], owner)
        for field, kind in (("items", "item"), ("entities", "entity")):
            for value in objective.get(field, []):
                check(kind, value, owner)
        for slot, item in objective.get("equipment_slots", {}).items():
            if slot.lower() not in SLOTS:
                errors.append(f"{owner}: unsupported equipment slot {slot}")
            check("item", item, owner)
        if "slot" in objective and objective["slot"].lower() not in SLOTS | {"any_armor"}:
            errors.append(f"{owner}: unsupported equipment slot {objective['slot']}")
        if "action" in objective and objective["action"] not in ACTIONS:
            errors.append(f"{owner}: unsupported action {objective['action']}")
        if objective.get("consume"):
            errors.append(f"{owner}: shipped objective cannot depend on inventory consumption")

    paths = ROOT.glob(f"data/{NATIVE}/quests/definitions/**/*.json")
    for path in sorted(paths):
        quest = json.loads(path.read_text(encoding="utf-8"))
        counts["quests"] += 1
        if "item" in quest["icon"]:
            check("item", quest["icon"]["item"], quest["id"])
        for objective in quest["objectives"]:
            check_objective(quest, objective)
        for reward in quest["rewards"]:
            if "item" in reward:
                check("item", reward["item"], quest["id"] + "/" + reward["id"])
    if counts["quests"] != 256:
        errors.append(f"Expected 256 quests, found {counts['quests']}")
    for kind, count in sorted(counts.items()):
        print(f"{kind}: {count}")
    for error in errors:
        print(error)
    print(f"Findings: {len(errors)}")
    return bool(errors)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("vanilla_jar", type=Path)
    raise SystemExit(audit(parser.parse_args().vanilla_jar))

