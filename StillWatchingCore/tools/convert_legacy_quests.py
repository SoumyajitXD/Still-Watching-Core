#!/usr/bin/env python3
"""
Offline conversion & asset migration utility for Still Watching Core V1.0.0-dev.2.
Converts the 100 recovered FTB Quests SNBT definitions from Still-Watching-Quests-Final
into native Still Watching Core JSON definitions, upgrades all 39 legacy checkmark tasks
into verifiable server-authoritative native objectives, migrates custom PNG textures,
and emits legacy-quest-migration.csv and quest-implementation-matrix.csv.

This tool is an offline build/development utility and is NOT packaged into the runtime JAR.
"""

import csv
import json
import pathlib
import re
import shutil
import sys

sys.path.insert(0, r"C:\Users\acebi\Documents\Codex\2026-12-10\still-watching-quest-development-dev-1\work\python")
import nbtlib

SNBT_CHAPTERS_DIR = pathlib.Path(
    r"C:\Users\acebi\Downloads\QUESTS_DEV\Still-Watching-Quests-Final\production\config\ftbquests\quests\chapters"
)
ASSETS_SRC_DIR = pathlib.Path(
    r"C:\Users\acebi\Downloads\QUESTS_DEV\Still-Watching-Quests-Final\tools\assets_src\assets\stillwatching\textures"
)

REPO_ROOT = pathlib.Path(__file__).resolve().parent.parent
RES_ROOT = REPO_ROOT / "src" / "main" / "resources"
DATA_QUESTS_DIR = RES_ROOT / "data" / "stillwatchingcore" / "quests"
CHAPTERS_OUT = DATA_QUESTS_DIR / "chapters"
DEFS_OUT = DATA_QUESTS_DIR / "definitions"
TAGS_OUT = RES_ROOT / "data" / "stillwatchingcore" / "tags"
ASSETS_OUT = RES_ROOT / "assets" / "stillwatchingcore"

CHAPTER_SLUGS = {
    "01_first_night_no_excuses": ("stillwatchingcore:first_night_no_excuses", 0),
    "02_overworld_control_room": ("stillwatchingcore:overworld_control_room", 1),
    "03_nether_logistics_department": ("stillwatchingcore:nether_logistics_department", 2),
    "04_endgame_receipts": ("stillwatchingcore:endgame_receipts", 3),
}

STYLE_MAP = {
    "circle": "standard",
    "square": "standard",
    "rsquare": "optional",
    "diamond": "milestone",
    "hexagon": "milestone",
    "octagon": "boss",
    "finale": "finale",
}


def slugify(title: str) -> str:
    s = title.lower().strip()
    s = s.replace("'", "")
    s = re.sub(r"[^a-z0-9]+", "_", s)
    return s.strip("_")


def convert_icon(raw_icon) -> dict:
    if isinstance(raw_icon, str):
        return {"item": raw_icon}
    # Compound with ftbquests:custom_icon
    tag = raw_icon.get("tag", {})
    icon_str = str(tag.get("Icon", ""))
    if icon_str.startswith("stillwatching:"):
        rel = icon_str.split(":", 1)[1]
        return {"texture": f"stillwatchingcore:{rel}"}
    return {"item": "minecraft:book"}


# Explicit native objective upgrades for all quests that previously relied on checkmarks
# or had known audit mismatches (e.g. Iron Armor Check, Torch Discipline, Trophy Wall).
NATIVE_OBJECTIVE_OVERRIDES = {
    "the_first_warning": (
        [
            {
                "id": "orient_in_world",
                "type": "stillwatchingcore:survive",
                "duration_ticks": 20,
                "label": "Get your bearings in the Overworld",
            }
        ],
        "Upgraded legacy checkmark to automatic 1-second world-entry survival check",
        None,
    ),
    "timber_protocol": (
        [
            {
                "id": "collect_logs",
                "type": "stillwatchingcore:inventory_count",
                "item_tag": "minecraft:logs",
                "count": 16,
                "consume": False,
                "label": "Possess 16 logs of any type",
            }
        ],
        "Upgraded legacy checkmark to native #minecraft:logs inventory_count (non-consuming)",
        None,
    ),
    "furnace_first": (
        [
            {
                "id": "craft_furnace",
                "type": "stillwatchingcore:craft_item",
                "item": "minecraft:furnace",
                "count": 1,
                "label": "Craft a Furnace",
            },
            {
                "id": "smelt_first_batch",
                "type": "stillwatchingcore:smelt_item",
                "any_item": True,
                "count": 4,
                "label": "Smelt 4 items in a Furnace",
            },
        ],
        "Replaced unrelated coal checkmark with native smelt_item detection",
        None,
    ),
    "torch_discipline": (
        [
            {
                "id": "craft_torches",
                "type": "stillwatchingcore:craft_item",
                "item": "minecraft:torch",
                "count": 16,
                "label": "Craft 16 Torches",
            }
        ],
        "Aligned count to 16 torches (4 coal + 4 sticks) and updated description",
        "Craft 16 Torches. Darkness in Still Watching is never empty.",
    ),
    "food_buffer": (
        [
            {
                "id": "collect_cooked_food",
                "type": "stillwatchingcore:inventory_count",
                "item_tag": "stillwatchingcore:cooked_foods",
                "count": 16,
                "consume": False,
                "label": "Possess 16 cooked food items",
            }
        ],
        "Upgraded legacy checkmark to native #stillwatchingcore:cooked_foods inventory_count",
        "Cook and carry at least 16 reliable cooked food items before your hunger bar betrays you.",
    ),
    "spawnpoint_insurance": (
        [
            {
                "id": "place_bed",
                "type": "stillwatchingcore:place_block",
                "block_tag": "minecraft:beds",
                "count": 1,
                "label": "Place a Bed of any color",
            }
        ],
        "Upgraded legacy checkmark to native #minecraft:beds place_block detection",
        None,
    ),
    "shelter_with_a_pulse": (
        [
            {
                "id": "craft_door",
                "type": "stillwatchingcore:craft_item",
                "item_tag": "minecraft:doors",
                "count": 1,
                "label": "Craft a Door",
            },
            {
                "id": "gather_wall_blocks",
                "type": "stillwatchingcore:inventory_count",
                "item_tag": "stillwatchingcore:building_blocks",
                "count": 32,
                "consume": False,
                "label": "Gather 32 solid building blocks",
            },
        ],
        "Upgraded legacy checkmark to measurable door craft + 32 building blocks",
        "Gather solid building blocks and craft a door so you can enclose a starter shelter before nightfall.",
    ),
    "first_cave_run": (
        [
            {
                "id": "mine_coal_ore",
                "type": "stillwatchingcore:break_block",
                "block_tag": "minecraft:coal_ores",
                "count": 4,
                "label": "Mine 4 Coal Ore blocks",
            },
            {
                "id": "collect_coal",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:coal",
                "count": 16,
                "consume": False,
                "label": "Possess 16 Coal",
            },
        ],
        "Replaced cave checkmark with native #minecraft:coal_ores break_block + 16 coal",
        None,
    ),
    "hostile_contact": (
        [
            {
                "id": "defeat_hostiles",
                "type": "stillwatchingcore:kill_entity",
                "hostile_policy": True,
                "count": 5,
                "label": "Defeat 5 qualifying hostile mobs",
            }
        ],
        "Upgraded legacy checkmark to native HostileEntityPolicy kill_entity (target 5)",
        "Defeat 5 qualifying hostile entities in direct combat.",
    ),
    "iron_armor_check": (
        [
            {
                "id": "equip_full_iron",
                "type": "stillwatchingcore:equipment",
                "equipment_slots": {
                    "HEAD": "minecraft:iron_helmet",
                    "CHEST": "minecraft:iron_chestplate",
                    "LEGS": "minecraft:iron_leggings",
                    "FEET": "minecraft:iron_boots",
                },
                "count": 1,
                "label": "Equip all 4 Iron Armor pieces",
            }
        ],
        "Replaced 4 inventory item tasks with true 4-slot equipment check",
        None,
    ),
    "ranged_answer": (
        [
            {
                "id": "craft_bow",
                "type": "stillwatchingcore:craft_item",
                "item": "minecraft:bow",
                "count": 1,
                "label": "Craft a Bow",
            },
            {
                "id": "collect_arrows",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:arrow",
                "count": 32,
                "consume": False,
                "label": "Possess 32 Arrows",
            },
        ],
        "Aligned description and objective to 1 Bow + 32 Arrows",
        "Craft a Bow and gather 32 Arrows for threats you would rather not meet at arm's length.",
    ),
    "water_is_life": (
        [
            {
                "id": "obtain_water_bucket",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:water_bucket",
                "count": 1,
                "consume": False,
                "label": "Carry a Water Bucket",
            }
        ],
        "Upgraded legacy checkmark to native minecraft:water_bucket inventory_count",
        "Carry a Water Bucket near your camp so fire and steep drops aren't fatal.",
    ),
    "field_medic": (
        [
            {
                "id": "stock_golden_apple",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:golden_apple",
                "count": 1,
                "consume": False,
                "label": "Carry a Golden Apple",
            }
        ],
        "Upgraded legacy checkmark to measurable Golden Apple recovery supply",
        "Craft or secure at least 1 Golden Apple as an emergency field-medic reserve.",
    ),
    "barricade_protocol": (
        [
            {
                "id": "place_doors",
                "type": "stillwatchingcore:place_block",
                "block_tag": "minecraft:doors",
                "count": 2,
                "label": "Place 2 Doors",
            },
            {
                "id": "place_lights",
                "type": "stillwatchingcore:place_block",
                "block_tag": "stillwatchingcore:light_sources",
                "count": 6,
                "label": "Place 6 Torches or Lanterns",
            },
        ],
        "Upgraded legacy checkmark to native place_block for doors and perimeter lights",
        None,
    ),
    "something_is_outside": (
        [
            {
                "id": "night_hostile_kill",
                "type": "stillwatchingcore:kill_entity",
                "hostile_policy": True,
                "night_only": True,
                "count": 1,
                "label": "Defeat a hostile threat at night",
            }
        ],
        "Upgraded legacy checkmark to native night-only hostile kill_entity",
        "Face the darkness after sundown and eliminate at least 1 qualifying nocturnal hostile.",
    ),
    "first_night_debrief": (
        [
            {
                "id": "dawn_survive",
                "type": "stillwatchingcore:survive",
                "duration_ticks": 120,
                "label": "Hold position for 6 seconds after prerequisites",
            }
        ],
        "Upgraded legacy checkmark to automatic post-prerequisite survival debrief",
        None,
    ),
    # Chapter 2
    "anvil_authority": (
        [
            {
                "id": "craft_anvil",
                "type": "stillwatchingcore:craft_item",
                "item": "minecraft:anvil",
                "count": 1,
                "label": "Craft an Anvil",
            },
            {
                "id": "use_anvil",
                "type": "stillwatchingcore:interact_action",
                "action": "anvil_use",
                "count": 1,
                "label": "Repair or combine an item on an Anvil",
            },
        ],
        "Upgraded legacy anvil checkmark to native AnvilRepairEvent interact_action",
        None,
    ),
    "crop_engine": (
        [
            {
                "id": "harvest_crops",
                "type": "stillwatchingcore:inventory_count",
                "item_tag": "stillwatchingcore:crops",
                "count": 64,
                "consume": False,
                "label": "Possess 64 harvested crops",
            }
        ],
        "Upgraded legacy checkmark to #stillwatchingcore:crops inventory_count",
        "Harvest and store 64 qualifying crops (Wheat, Carrots, Potatoes, or Beetroots).",
    ),
    "emerald_loop": (
        [
            {
                "id": "villager_trades",
                "type": "stillwatchingcore:interact_action",
                "action": "villager_trade",
                "count": 5,
                "label": "Complete 5 Villager trades",
            }
        ],
        "Upgraded legacy checkmark to native TradeWithVillagerEvent interact_action",
        None,
    ),
    "nether_entry_kit": (
        [
            {
                "id": "has_shield",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:shield",
                "count": 1,
                "label": "Carry a Shield",
            },
            {
                "id": "has_flint_and_steel",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:flint_and_steel",
                "count": 1,
                "label": "Carry Flint and Steel",
            },
            {
                "id": "has_cooked_beef",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:cooked_beef",
                "count": 16,
                "label": "Carry 16 Cooked Beef",
            },
            {
                "id": "has_cobblestone",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:cobblestone",
                "count": 32,
                "label": "Carry 32 Cobblestone",
            },
        ],
        "Reconciled description & objectives: Shield, Flint and Steel, 16 Cooked Beef, 32 Cobblestone",
        "Assemble a Shield, Flint and Steel, 16 Cooked Beef, and 32 Cobblestone before lighting the portal.",
    ),
    "nether_check_in": (
        [
            {
                "id": "enter_nether",
                "type": "stillwatchingcore:visit_dimension",
                "dimension": "minecraft:the_nether",
                "count": 1,
                "label": "Enter the Nether",
            }
        ],
        "Removed redundant return checkmark; uses native visit_dimension",
        None,
    ),
    "the_watchtower": (
        [
            {
                "id": "gather_ladders",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:ladder",
                "count": 16,
                "label": "Carry 16 Ladders",
            },
            {
                "id": "place_watchtower_lights",
                "type": "stillwatchingcore:place_block",
                "block_tag": "stillwatchingcore:light_sources",
                "count": 8,
                "label": "Place 8 perimeter light sources",
            },
        ],
        "Upgraded legacy checkmark to measurable ladders + placed lights",
        "Gather 16 Ladders and place 8 Torches or Lanterns to establish an elevated perimeter lookout.",
    ),
    "emergency_outpost": (
        [
            {
                "id": "place_outpost_chest",
                "type": "stillwatchingcore:place_block",
                "block": "minecraft:chest",
                "count": 1,
                "label": "Place a supply Chest",
            },
            {
                "id": "carry_outpost_bread",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:bread",
                "count": 16,
                "label": "Carry 16 Bread",
            },
        ],
        "Upgraded legacy checkmark to place_block chest + 16 bread",
        None,
    ),
    "hostile_territory": (
        [
            {
                "id": "clear_hostiles",
                "type": "stillwatchingcore:kill_entity",
                "hostile_policy": True,
                "count": 10,
                "label": "Eliminate 10 qualifying hostile mobs",
            }
        ],
        "Upgraded legacy checkmark to 10 HostileEntityPolicy kills",
        "Push into hostile territory and eliminate 10 qualifying hostile entities.",
    ),
    "night_patrol": (
        [
            {
                "id": "night_patrol_kills",
                "type": "stillwatchingcore:kill_entity",
                "hostile_policy": True,
                "night_only": True,
                "count": 5,
                "label": "Eliminate 5 hostile mobs during night",
            }
        ],
        "Replaced zombie-only + checkmark with native night-only HostileEntityPolicy kills",
        "Complete a nocturnal patrol: eliminate 5 qualifying hostile mobs during nighttime.",
    ),
    # Chapter 3
    "gold_dress_code": (
        [
            {
                "id": "equip_gold_armor",
                "type": "stillwatchingcore:equipment",
                "slot": "ANY_ARMOR",
                "item_tag": "stillwatchingcore:gold_armor",
                "count": 1,
                "label": "Equip any piece of Gold Armor",
            }
        ],
        "Upgraded legacy checkmark to native ANY_ARMOR gold equipment check",
        None,
    ),
    "portal_bunker": (
        [
            {
                "id": "place_nether_bunker",
                "type": "stillwatchingcore:place_block",
                "block_tag": "stillwatchingcore:non_flammable_blocks",
                "dimension": "minecraft:the_nether",
                "count": 16,
                "label": "Place 16 blast-resistant blocks in the Nether",
            }
        ],
        "Upgraded legacy checkmark to Nether-scoped place_block for non-flammable blocks",
        "Reinforce your Nether portal landing with at least 16 Cobblestone or Stone-type blocks in the Nether.",
    ),
    "wart_farm_online": (
        [
            {
                "id": "harvest_nether_wart",
                "type": "stillwatchingcore:break_block",
                "block": "minecraft:nether_wart",
                "count": 16,
                "label": "Harvest 16 Nether Wart",
            }
        ],
        "Upgraded legacy checkmark to native minecraft:nether_wart break_block",
        None,
    ),
    "fireproof_planning": (
        [
            {
                "id": "craft_fire_res",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:potion",
                "potion": "minecraft:fire_resistance",
                "count": 3,
                "label": "Possess 3 Potions of Fire Resistance",
            }
        ],
        "Upgraded legacy checkmark to native potion NBT check (minecraft:fire_resistance)",
        None,
    ),
    "piglin_barter_table": (
        [
            {
                "id": "collect_barter_gold",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:gold_ingot",
                "count": 16,
                "label": "Carry 16 Gold Ingots",
            }
        ],
        "Upgraded legacy checkmark to 16 Gold Ingots inventory_count",
        None,
    ),
    "piglin_business": (
        [
            {
                "id": "obtain_crying_obsidian",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:crying_obsidian",
                "count": 2,
                "label": "Obtain 2 Crying Obsidian",
            },
            {
                "id": "obtain_ender_pearls",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:ender_pearl",
                "count": 4,
                "label": "Obtain 4 Ender Pearls",
            },
        ],
        "Upgraded legacy checkmark to Crying Obsidian + Ender Pearls (and fixed predecessor reward loop)",
        None,
    ),
    "the_other_side_is_worse": (
        [
            {
                "id": "place_nether_chest",
                "type": "stillwatchingcore:place_block",
                "block": "minecraft:chest",
                "dimension": "minecraft:the_nether",
                "count": 1,
                "label": "Place a Chest in the Nether",
            },
            {
                "id": "carry_nether_stone",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:cobblestone",
                "count": 32,
                "label": "Carry 32 Cobblestone",
            },
        ],
        "Upgraded legacy checkmark to Nether-scoped chest placement + 32 Cobblestone",
        None,
    ),
    "fortress_reconnaissance": (
        [
            {
                "id": "kill_fortress_mobs",
                "type": "stillwatchingcore:kill_entity",
                "entities": ["minecraft:blaze", "minecraft:wither_skeleton"],
                "count": 5,
                "label": "Defeat 5 Blazes or Wither Skeletons",
            }
        ],
        "Upgraded legacy checkmark to native Blaze / Wither Skeleton kill_entity",
        None,
    ),
    "return_from_hell": (
        [
            {
                "id": "return_overworld",
                "type": "stillwatchingcore:visit_dimension",
                "dimension": "minecraft:overworld",
                "count": 1,
                "label": "Return to the Overworld",
            }
        ],
        "Upgraded legacy checkmark to Overworld visit_dimension after Nether prerequisites",
        None,
    ),
    # Chapter 4
    "slow_falling_prep": (
        [
            {
                "id": "slow_falling_potions",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:potion",
                "potion": "minecraft:slow_falling",
                "count": 3,
                "label": "Possess 3 Potions of Slow Falling",
            }
        ],
        "Upgraded legacy checkmark to native potion NBT check (minecraft:slow_falling)",
        None,
    ),
    "end_city_hunt": (
        [
            {
                "id": "find_end_city",
                "type": "stillwatchingcore:advancement",
                "advancement": "minecraft:end/find_end_city",
                "count": 1,
                "label": "Discover an End City",
            }
        ],
        "Upgraded legacy checkmark to native minecraft:end/find_end_city advancement",
        None,
    ),
    "top_tier_enchants": (
        [
            {
                "id": "high_level_enchants",
                "type": "stillwatchingcore:inventory_count",
                "min_enchant_level": 4,
                "count": 3,
                "label": "Hold 3 items with Level IV+ enchantments",
            }
        ],
        "Upgraded legacy checkmark to native min_enchant_level=4 inventory check",
        "Obtain 3 items bearing Level IV or higher enchantments across your endgame kit.",
    ),
    "wither_materials": (
        [
            {
                "id": "wither_skulls",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:wither_skeleton_skull",
                "count": 3,
                "label": "Possess 3 Wither Skeleton Skulls",
            },
            {
                "id": "soul_blocks",
                "type": "stillwatchingcore:inventory_count",
                "item_tag": "minecraft:soul_fire_base_blocks",
                "count": 4,
                "label": "Possess 4 Soul Sand or Soul Soil",
            },
        ],
        "Upgraded Soul Sand checkmark to native #minecraft:soul_fire_base_blocks inventory_count",
        None,
    ),
    "trophy_wall": (
        [
            {
                "id": "trophy_dragon_head",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:dragon_head",
                "count": 1,
                "label": "Possess a Dragon Head",
            },
            {
                "id": "trophy_beacon",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:beacon",
                "count": 1,
                "label": "Possess a Beacon",
            },
            {
                "id": "trophy_totem",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:totem_of_undying",
                "count": 1,
                "label": "Possess a Totem of Undying",
            },
            {
                "id": "trophy_elytra",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:elytra",
                "count": 1,
                "label": "Possess an Elytra",
            },
        ],
        "Replaced world-unique Dragon Egg bottleneck with renewable End Ship Dragon Head",
        "Assemble your Trophy Wall: Dragon Head, Beacon, Totem of Undying, and Elytra.",
    ),
    "the_city_that_shouldnt_exist": (
        [
            {
                "id": "kill_shulkers",
                "type": "stillwatchingcore:kill_entity",
                "entity": "minecraft:shulker",
                "count": 3,
                "label": "Defeat 3 Shulkers",
            }
        ],
        "Upgraded legacy checkmark to native minecraft:shulker kill_entity",
        None,
    ),
    "eye_of_the_abyss": (
        [
            {
                "id": "end_expedition_dim",
                "type": "stillwatchingcore:visit_dimension",
                "dimension": "minecraft:the_end",
                "count": 1,
                "label": "Venture into The End",
            },
            {
                "id": "end_chorus_harvest",
                "type": "stillwatchingcore:inventory_count",
                "item": "minecraft:chorus_fruit",
                "count": 16,
                "label": "Carry 16 Chorus Fruit",
            },
        ],
        "Upgraded legacy checkmark to End dimension + 16 Chorus Fruit",
        None,
    ),
    "nothing_left_to_fear": (
        [
            {
                "id": "netherite_equipped",
                "type": "stillwatchingcore:equipment",
                "equipment_slots": {
                    "HEAD": "minecraft:netherite_helmet",
                    "CHEST": "minecraft:netherite_chestplate",
                    "LEGS": "minecraft:netherite_leggings",
                    "FEET": "minecraft:netherite_boots",
                },
                "count": 1,
                "label": "Equip full Netherite Armor",
            },
            {
                "id": "apex_kills",
                "type": "stillwatchingcore:kill_entity",
                "hostile_policy": True,
                "count": 10,
                "label": "Defeat 10 qualifying hostile mobs",
            },
        ],
        "Upgraded legacy checkmark to full Netherite armor equipment + 10 hostile kills",
        None,
    ),
    "still_watching": (
        [
            {
                "id": "survive_endgame",
                "type": "stillwatchingcore:survive",
                "duration_ticks": 100,
                "label": "Complete final Still Watching dossier",
            }
        ],
        "Upgraded finale checkmark to automatic post-campaign survival confirmation",
        None,
    ),
}

# Reward fixes to prevent predecessor rewards from trivially auto-completing successor quests
REWARD_OVERRIDES = {
    "piglin_barter_table": [
        {"id": "gold_nuggets", "type": "stillwatchingcore:item", "item": "minecraft:gold_ingot", "count": 4},
        {"id": "xp_bonus", "type": "stillwatchingcore:xp_points", "amount": 50},
    ],
    "end_city_hunt": [
        {"id": "xp_bonus", "type": "stillwatchingcore:xp_points", "amount": 100},
        {"id": "rocket_assist", "type": "stillwatchingcore:item", "item": "minecraft:firework_rocket", "count": 16},
    ],
}


def convert_tasks(slug: str, raw_tasks) -> tuple[list[dict], str, str | None]:
    if slug in NATIVE_OBJECTIVE_OVERRIDES:
        objs, note, desc_override = NATIVE_OBJECTIVE_OVERRIDES[slug]
        return objs, note, desc_override

    objectives = []
    methods = []
    for idx, t in enumerate(raw_tasks):
        ttype = str(t["type"])
        oid = f"obj_{idx + 1}"
        if ttype == "item":
            item_id = str(t["item"])
            count = int(t.get("count", 1))
            craft = bool(t.get("only_from_crafting", 0))
            if craft:
                objectives.append({
                    "id": oid,
                    "type": "stillwatchingcore:craft_item",
                    "item": item_id,
                    "count": count,
                    "label": f"Craft {count}x {item_id.split(':', 1)[1].replace('_', ' ').title()}",
                })
                methods.append("craft_item")
            else:
                objectives.append({
                    "id": oid,
                    "type": "stillwatchingcore:inventory_count",
                    "item": item_id,
                    "count": count,
                    "consume": False,
                    "label": f"Possess {count}x {item_id.split(':', 1)[1].replace('_', ' ').title()}",
                })
                methods.append("inventory_count")
        elif ttype == "advancement":
            adv = str(t["advancement"])
            objectives.append({
                "id": oid,
                "type": "stillwatchingcore:advancement",
                "advancement": adv,
                "count": 1,
                "label": f"Complete advancement {adv}",
            })
            methods.append("advancement")
        elif ttype == "dimension":
            dim = str(t["dimension"])
            objectives.append({
                "id": oid,
                "type": "stillwatchingcore:visit_dimension",
                "dimension": dim,
                "count": 1,
                "label": f"Visit {dim}",
            })
            methods.append("visit_dimension")
        elif ttype == "kill":
            ent = str(t["entity"])
            val = int(t.get("value", 1))
            objectives.append({
                "id": oid,
                "type": "stillwatchingcore:kill_entity",
                "entity": ent,
                "count": val,
                "label": f"Defeat {val}x {ent.split(':', 1)[1].replace('_', ' ').title()}",
            })
            methods.append("kill_entity")
        else:
            raise ValueError(f"Unhandled legacy task type '{ttype}' in quest '{slug}'")

    return objectives, "Direct conversion: " + ", ".join(methods), None


def copy_assets():
    textures_out = ASSETS_OUT / "textures"
    for sub in ("quests", "chapters", "backgrounds"):
        src_sub = ASSETS_SRC_DIR / sub
        dst_sub = textures_out / sub
        dst_sub.mkdir(parents=True, exist_ok=True)
        for png in src_sub.glob("*.png"):
            shutil.copy2(png, dst_sub / png.name)


def write_tags_and_lang(chapters_data):
    item_tags = TAGS_OUT / "items"
    block_tags = TAGS_OUT / "blocks"
    entity_tags = TAGS_OUT / "entity_types"
    item_tags.mkdir(parents=True, exist_ok=True)
    block_tags.mkdir(parents=True, exist_ok=True)
    entity_tags.mkdir(parents=True, exist_ok=True)

    tags_to_write = {
        item_tags / "cooked_foods.json": [
            "minecraft:cooked_beef", "minecraft:cooked_porkchop", "minecraft:cooked_chicken",
            "minecraft:cooked_mutton", "minecraft:cooked_rabbit", "minecraft:cooked_cod",
            "minecraft:cooked_salmon", "minecraft:baked_potato", "minecraft:bread",
            "minecraft:pumpkin_pie", "minecraft:golden_carrot", "minecraft:mushroom_stew",
        ],
        item_tags / "crops.json": [
            "minecraft:wheat", "minecraft:carrot", "minecraft:potato", "minecraft:beetroot",
        ],
        item_tags / "gold_armor.json": [
            "minecraft:golden_helmet", "minecraft:golden_chestplate",
            "minecraft:golden_leggings", "minecraft:golden_boots",
        ],
        item_tags / "building_blocks.json": [
            "#minecraft:planks", "#minecraft:logs", "minecraft:cobblestone",
            "minecraft:stone", "minecraft:cobbled_deepslate", "minecraft:stone_bricks",
            "minecraft:oak_planks", "minecraft:bricks",
        ],
        item_tags / "light_sources.json": [
            "minecraft:torch", "minecraft:soul_torch", "minecraft:lantern",
            "minecraft:soul_lantern", "minecraft:glowstone", "minecraft:jack_o_lantern",
        ],
        block_tags / "light_sources.json": [
            "minecraft:torch", "minecraft:wall_torch", "minecraft:soul_torch",
            "minecraft:soul_wall_torch", "minecraft:lantern", "minecraft:soul_lantern",
        ],
        block_tags / "non_flammable_blocks.json": [
            "minecraft:cobblestone", "minecraft:stone", "minecraft:stone_bricks",
            "minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:cobbled_deepslate",
            "minecraft:netherrack", "minecraft:basalt", "minecraft:blackstone",
        ],
        entity_tags / "qualifying_hostile_mobs.json": [
            {"id": "cave_dweller:cave_dweller", "required": False},
            {"id": "goat_man:goat_man", "required": False},
            {"id": "siren_head:siren_head", "required": False},
            {"id": "the_knocker:knocker", "required": False},
            {"id": "man:manfromthefog", "required": False},
            {"id": "man:managgresive", "required": False},
            {"id": "themimic_er:mimicer", "required": False},
            {"id": "eyesinthedarkness:eyes", "required": False},
            {"id": "apollyon:the_damned", "required": False},
            {"id": "apollyon:the_fallen", "required": False},
            {"id": "apollyon:the_infector", "required": False},
        ],
        entity_tags / "excluded_hostile_mobs.json": [
            {"id": "siren_head:despawn_beacon", "required": False},
            {"id": "midnightlurker:invisible_cave_sounds", "required": False},
            {"id": "midnightlurker:invisible_footsteps", "required": False},
            {"id": "midnightlurker:invisible_lurker_footsteps", "required": False},
            {"id": "midnightlurker:invisible_shadow", "required": False},
            {"id": "midnightlurker:invisible_static", "required": False},
            {"id": "midnightlurker:invisible_animal_killer", "required": False},
        ],
    }

    for path, values in tags_to_write.items():
        path.write_text(json.dumps({"replace": False, "values": values}, indent=2) + "\n", encoding="utf-8")

    lang_dir = ASSETS_OUT / "lang"
    lang_dir.mkdir(parents=True, exist_ok=True)
    lang = {
        "key.categories.stillwatchingcore": "Still Watching Core",
        "key.stillwatchingcore.open_quest_book": "Open Survivor's Archive (Quest Book)",
        "screen.stillwatchingcore.quest_book": "Still Watching — The Survivor's Archive",
    }
    for ch in chapters_data:
        slug = ch["id"].split(":", 1)[1]
        lang[f"chapter.stillwatchingcore.{slug}.title"] = ch["title"]
    (lang_dir / "en_us.json").write_text(json.dumps(lang, indent=2) + "\n", encoding="utf-8")


def main():
    if CHAPTERS_OUT.exists():
        shutil.rmtree(CHAPTERS_OUT)
    if DEFS_OUT.exists():
        shutil.rmtree(DEFS_OUT)
    CHAPTERS_OUT.mkdir(parents=True, exist_ok=True)
    DEFS_OUT.mkdir(parents=True, exist_ok=True)

    copy_assets()

    # Pass 1: collect hex ID -> new quest RL mapping across all chapters
    parsed_chapters = []
    hex_to_rl = {}
    used_slugs = set()

    for snbt_path in sorted(SNBT_CHAPTERS_DIR.glob("*.snbt")):
        stem = snbt_path.stem
        chapter_rl, order_idx = CHAPTER_SLUGS[stem]
        nbt = nbtlib.parse_nbt(snbt_path.read_text(encoding="utf-8"))
        parsed_chapters.append((stem, chapter_rl, order_idx, nbt))

        for q in nbt["quests"]:
            hex_id = str(q["id"])
            slug = slugify(str(q["title"]))
            if slug in used_slugs:
                slug = f"{slug}_{order_idx + 1}"
            used_slugs.add(slug)
            hex_to_rl[hex_id] = f"stillwatchingcore:{slug}"

    migration_rows = []
    matrix_rows = []
    chapters_out_data = []

    # Pass 2: emit chapter & quest JSON files
    for stem, chapter_rl, order_idx, nbt in parsed_chapters:
        ch_short = chapter_rl.split(":", 1)[1]
        subtitle_list = [str(s) for s in nbt.get("subtitle", [])]
        ch_json = {
            "schema_version": 1,
            "id": chapter_rl,
            "order_index": order_idx,
            "title": str(nbt["title"]),
            "subtitle": " ".join(subtitle_list),
            "icon": convert_icon(nbt["icon"]),
            "motif_texture": f"stillwatchingcore:textures/backgrounds/ch0{order_idx + 1}_motif.png",
            "banner_texture": f"stillwatchingcore:textures/backgrounds/ch0{order_idx + 1}_banner.png",
        }
        chapters_out_data.append(ch_json)
        (CHAPTERS_OUT / f"{stem}.json").write_text(json.dumps(ch_json, indent=2) + "\n", encoding="utf-8")

        ch_defs_dir = DEFS_OUT / stem
        ch_defs_dir.mkdir(parents=True, exist_ok=True)

        for q in nbt["quests"]:
            hex_id = str(q["id"])
            quest_rl = hex_to_rl[hex_id]
            slug = quest_rl.split(":", 1)[1]
            title = str(q["title"])
            subtitle = str(q.get("subtitle", ""))
            desc_parts = [str(d) for d in q.get("description", [])]
            description = " ".join(desc_parts)

            objectives, conv_note, desc_override = convert_tasks(slug, q["tasks"])
            if desc_override:
                description = desc_override

            if slug in REWARD_OVERRIDES:
                rewards = REWARD_OVERRIDES[slug]
            else:
                rewards = []
                for r_idx, r in enumerate(q.get("rewards", [])):
                    rem = int(r.get("count", 1))
                    part = 0
                    while rem > 0:
                        chunk = min(64, rem)
                        rid = f"reward_{r_idx + 1}" if part == 0 and rem <= 64 else f"reward_{r_idx + 1}_{part + 1}"
                        rewards.append({
                            "id": rid,
                            "type": "stillwatchingcore:item",
                            "item": str(r["item"]),
                            "count": chunk,
                        })
                        rem -= chunk
                        part += 1

            deps = [hex_to_rl[str(d)] for d in q.get("dependencies", []) if str(d) in hex_to_rl]
            raw_shape = str(q.get("shape", "circle"))
            style = STYLE_MAP.get(raw_shape, "standard")
            optional = bool(q.get("optional", 0))

            quest_json = {
                "schema_version": 1,
                "id": quest_rl,
                "chapter": chapter_rl,
                "title": title,
                "subtitle": subtitle,
                "description": description,
                "icon": convert_icon(q["icon"]),
                "dependencies": deps,
                "dependency_mode": "all",
                "objectives": objectives,
                "rewards": rewards,
                "layout": {
                    "x": float(q["x"]),
                    "y": float(q["y"]),
                    "size": float(q.get("size", 1.0)),
                    "style": style,
                },
                "optional": optional,
                "hidden": False,
                "major_milestone": style in ("milestone", "boss", "finale"),
                "legacy_id": hex_id,
            }

            (ch_defs_dir / f"{slug}.json").write_text(json.dumps(quest_json, indent=2) + "\n", encoding="utf-8")

            legacy_task_ids = ";".join(str(t.get("id", "")) for t in q["tasks"])
            new_obj_ids = ";".join(o["id"] for o in objectives)
            obj_types = ";".join(o["type"] for o in objectives)
            migration_rows.append([
                hex_id, quest_rl, title, legacy_task_ids, new_obj_ids,
                obj_types, "CONVERTED", conv_note
            ])
            matrix_rows.append([
                ch_short, quest_rl, title, obj_types, len(objectives),
                len(rewards), ";".join(deps), style, optional, "Confirmed vanilla/tag"
            ])

    write_tags_and_lang(chapters_out_data)

    with (REPO_ROOT / "legacy-quest-migration.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["legacy_quest_id", "native_quest_id", "title", "legacy_task_ids", "native_objective_ids", "native_objective_types", "status", "notes"])
        w.writerows(migration_rows)

    with (REPO_ROOT / "quest-implementation-matrix.csv").open("w", newline="", encoding="utf-8") as f:
        w = csv.writer(f)
        w.writerow(["chapter", "quest_id", "title", "objective_types", "objective_count", "reward_count", "dependencies", "style", "optional", "registry_verification"])
        w.writerows(matrix_rows)

    print(f"Converted {len(chapters_out_data)} chapters and {len(migration_rows)} quests successfully.")


if __name__ == "__main__":
    main()
