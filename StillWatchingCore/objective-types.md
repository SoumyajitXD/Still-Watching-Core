# Native Objective Types (`1.0.0-dev.2`)

| Type (`stillwatchingcore:*`) | Trigger | Semantics | Key Parameters |
|---|---|---|---|
| `inventory_count` | Pickup, craft, smelt, container close, login, respawn, bounded reconciliation | State-based, non-consuming | `item`, `items`, `item_tag`, `potion`, `min_enchant_level`, `count` |
| `equipment` | `LivingEquipmentChangeEvent`, login, respawn, unlock | State-based | `equipment_slots` map or `slot` (`HEAD`/`CHEST`/`LEGS`/`FEET`/`ANY_ARMOR`) + item/tag |
| `kill_entity` | `LivingDeathEvent` (`LOWEST`), real `ServerPlayer` melee/projectile | Cumulative (256-UUID dedup) | `hostile_policy`, `entity`, `entities`, `entity_tag`, `night_only`, `dimension`, `count` |
| `craft_item` | `PlayerEvent.ItemCraftedEvent` | Cumulative | `item`, `items`, `item_tag`, `count` |
| `smelt_item` | `PlayerEvent.ItemSmeltedEvent` | Cumulative | `any_item`, `item`, `items`, `item_tag`, `count` |
| `visit_dimension` | `PlayerChangedDimensionEvent`, login, respawn, unlock | State-based | `dimension` |
| `advancement` | `AdvancementEarnEvent`, login, respawn, unlock | State-based | `advancement` |
| `place_block` | `BlockEvent.EntityPlaceEvent` | Cumulative | `block`, `block_tag`, `dimension`, `count` |
| `break_block` | `BlockEvent.BreakEvent` | Cumulative | `block`, `block_tag`, `dimension`, `count` |
| `interact_action` | `AnvilRepairEvent`, `TradeWithVillagerEvent`, `PlayerSleepInBedEvent`, `RightClickBlock` | Cumulative | `action` (`anvil_use`, `villager_trade`, `sleep_in_bed`, `block_interact`), `count` |
| `survive` | Throttled `PlayerTickEvent` (every `reconciliationIntervalTicks`) | Cumulative | `duration_ticks`, `night_only`, `dimension` |
