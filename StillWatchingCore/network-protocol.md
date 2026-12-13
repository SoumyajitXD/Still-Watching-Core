# Network Protocol (`swcore-1`)

Channel: `stillwatchingcore:main` | Protocol Version: `swcore-1` (strict equality on client and server).

## Packets

| ID | Direction | Class | Purpose |
|---:|---|---|---|
| 0 | `PLAY_TO_CLIENT` | `S2CSyncDefinitionsPacket` | Full chapter & quest definitions on login / datapack reload |
| 1 | `PLAY_TO_CLIENT` | `S2CSyncPlayerProgressPacket` | Full player progress snapshot on login / resync |
| 2 | `PLAY_TO_CLIENT` | `S2CProgressDeltaPacket` | Incremental objective updates, completions, unlocks, tracked quest |
| 3 | `PLAY_TO_CLIENT` | `S2CRewardClaimResultPacket` | Explicit reward claim feedback (`SUCCESS`, `INSUFFICIENT_INVENTORY_SPACE`, etc.) |
| 4 | `PLAY_TO_SERVER` | `C2SRequestSnapshotPacket` | Rate-limited (1000 ms) resync request |
| 5 | `PLAY_TO_SERVER` | `C2SClaimRewardPacket` | Rate-limited (150 ms) reward claim request |
| 6 | `PLAY_TO_SERVER` | `C2SSetTrackedQuestPacket` | Rate-limited (100 ms) tracked quest HUD update |

All packets enforce `NetworkDirection`, main-thread `enqueueWork`, bounded string/collection lengths (`PacketCodecBounds`), and `ResourceLocation.tryParse` validation.
