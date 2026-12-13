# Architecture — Still Watching Core 1.0.0-dev.2

## Design Principles

- **Server-Authoritative**: All objective evaluation, quest completion, persistence, and reward delivery occur exclusively on the server (`ServerPlayer`). Clients receive synchronized snapshots and incremental deltas.
- **Indexed Event Routing**: `QuestRegistrySnapshot` pre-indexes objectives by `QuestObjectiveType` and reverse dependency edges (`directDependents`), avoiding full-book scans on gameplay events.
- **Sidedness Isolation**: All `net.minecraft.client.*` classes live under `com.soumyajitxd.stillwatchingcore.client.*` and are wired via `DistExecutor.safeRunWhenOn(Dist.CLIENT, ...)` and `ClientPacketSink`.

## Package Layout

- `quest.definition`: Immutable records (`ChapterDefinition`, `QuestDefinition`, `ObjectiveDefinition`, `RewardDefinition`), strict JSON parser, graph/schema validator, and atomic `QuestRegistryManager`.
- `quest.objective`: Canonical `QuestObjectiveType` constants and state-vs-cumulative semantics.
- `quest.progression`: `QuestState` (`LOCKED`, `AVAILABLE`, `IN_PROGRESS`, `COMPLETED`, `CLAIMED`), `PlayerQuestData`, `ProgressDelta`, and `QuestProgressionEngine`.
- `quest.persistence`: Overworld `SavedData` (`QuestSavedData`), `QuestNbtCodec`, and `QuestStorageService`.
- `quest.reward`: `QuestRewardService` with server-side reward lookup and inventory capacity simulation.
- `gameplay.detection` & `event`: `TimberProtocolDetector`, `HostileContactDetector`, `IronArmorCheckDetector`, `HostileEntityPolicy`, `NativeObjectiveEvaluator`, and `QuestGameplayEvents`.
- `network`: `StillWatchingNetwork` (`swcore-1`), bounded packet codecs, and `ServerRateLimiter`.
- `client`: `QuestBookScreen`, `QuestGraphMath`, `QuestHudOverlays`, `QuestNotificationQueue`, `ClientQuestCache`, and `ClientBootstrap`.
- `command` & `config`: `/stillwatchingcore` diagnostics and `COMMON`/`CLIENT` Forge configs.
