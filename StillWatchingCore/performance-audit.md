# Performance Audit — Still Watching Core 1.0.0-dev.2

## Design Targets (Verified by Static Inspection; Runtime FPS/TPS NOT RUN)
- **Zero Per-Tick Full-Book Scans**: `QuestRegistrySnapshot` indexes objectives by `QuestObjectiveType` and reverse dependencies (`directDependents`).
- **Bounded Low-Frequency Reconciliation**: `TickEvent.PlayerTickEvent` runs only once every `reconciliationIntervalTicks` (default `40` ticks / 2s), evaluating only unlocked `survive` and `inventory_count` objectives for that player.
- **No Global Entity Scanning or Forced Chunk Loading**: Kill detection is purely event-driven (`LivingDeathEvent` with bounded 256-entry UUID deduplication).
- **Incremental Network Sync**: Normal gameplay events send `S2CProgressDeltaPacket` instead of full definition/progress snapshots.
- **Lightweight Client Rendering**: `QuestBookScreen` uses `GuiGraphics.enableScissor` clipping, off-screen node culling, cached wrapped description `FormattedCharSequence`s, and zero shaders or blur passes for Intel UHD 730 efficiency.

## dev.3 offline workload (2026-12-13)
On Windows 11, Intel i3-12100, Java 17.0.17, QuestOfflineWorkloadTest parsed the pre-addition 100 definitions and current 128 definitions, built the real indexed registry, and exercised direct-dependents lookups, empty-state reward eligibility and graph coordinate conversion for every quest. Input strings were already loaded, so disk I/O is excluded. Five warmups preceded 20 timed iterations per set; this is one local sample on a shared machine, not a statistically controlled benchmark.

| Workload | Median | p95 |
| --- | ---: | ---: |
| 100 definitions | 4.252 ms | 9.375 ms |
| 128 definitions | 4.592 ms | 10.906 ms |

This does not measure in-game FPS, TPS, event dispatch, inventory reconciliation, completion propagation, serialization, search, notifications or synthetic 256/512 registries. Those requested workloads remain outstanding.

A second clean-build run on the same machine produced medians/p95 of 3.146/5.535 ms (100) and 2.618/3.841 ms (128). The reversal between runs illustrates JVM warm-up and system noise; do not interpret these as evidence that more quests improve performance.
