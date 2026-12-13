# Reward Types & Delivery (`1.0.0-dev.2`)

## Supported Types
- `stillwatchingcore:item`: Grants `count` (`1..64`) of `item` (`ResourceLocation`).
- `stillwatchingcore:xp_points`: Grants `amount` (`1..100000`) experience points.
- `stillwatchingcore:xp_levels`: Grants `amount` (`1..1000`) experience levels.

Arbitrary command rewards are intentionally **not** supported.

## Authorization & Capacity Rules
- Server derives all reward contents from its own `QuestRegistrySnapshot`; client packets only supply `(questId, rewardId)` or `claimAll`.
- Claims require `questSystemEnabled && rewardClaimingEnabled`, a valid `COMPLETED` quest, and an unclaimed `rewardId`.
- Before mutating inventory for `item` rewards, `QuestRewardService.canFitStackInInventory` simulates the 36 main inventory slots. If full, the claim is rejected with `INSUFFICIENT_INVENTORY_SPACE` without partial loss.
- **Crash-consistency limitation**: Inventory mutation and `SavedData.markUpdated()` occur sequentially in memory on the server thread; disk flush happens on Minecraft's world-save cycle.
