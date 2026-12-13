# Security Audit — Still Watching Core 1.0.0-dev.3

## Findings & Mitigations
1. **Server-Authoritative Progression**: Clients cannot submit objective completions or progress values; only `C2SRequestSnapshotPacket`, `C2SClaimRewardPacket`, and `C2SSetTrackedQuestPacket` exist.
2. **Reward Authorization**: `QuestRewardService` derives all reward types, items, and amounts strictly from the server's `QuestRegistrySnapshot`, verifies quest completion and unclaimed status, and executes on the main server thread.
3. **No Command Rewards**: Arbitrary command execution rewards are not supported.
4. **Packet Validation & Rate Limiting**:
   - `NetworkDirection` enforced per message in `StillWatchingNetwork`.
   - `PacketCodecBounds` enforces max collection sizes (`MAX_CHAPTERS=64`, `MAX_QUESTS=512`, `MAX_OBJECTIVES=32`, `MAX_REWARDS=16`), string lengths, and `ResourceLocation.tryParse`.
   - `ServerRateLimiter` (bounded 512-entry LRU) throttles snapshot requests (1000 ms), reward claims (150 ms), and tracking updates (100 ms).
5. **Definition & Persistence Safety**: Unknown JSON fields and unsupported schema versions are rejected; failed reloads retain the previous valid snapshot. Future NBT schema versions trigger read-only preservation mode.
6. **Command Permissions**: All `/stillwatchingcore` diagnostic subcommands require permission level 2.

## Limits and recovery

- Claim requests contain no player identity or item amount: the handler obtains
  the sender from Forge, applies a per-player rate limit, and executes server-side.
  Both claim paths check the server's completion and claimed state. Claim All stops
  on the first delivery failure and records each completed reward individually.
- Item delivery preflights capacity in the 36 main inventory slots, and does not
  intentionally drop overflow. This is not a transactional inventory API: an
  exception or unexpected divergence between preflight and insertion is not
  rolled back. Exercise full inventory and modded inventory cases in runtime tests.
- Inventory/experience and quest SavedData are persisted independently. A crash
  between delivery and durable persistence may lose or duplicate rewards. The
  existing architecture cannot guarantee crash atomicity; back up the world and
  investigate affected player state after an unclean shutdown. No automatic
  replay is performed as a recovery mechanism.
- Unknown fields in parsed save records now trigger read-only preservation so
  that fields this version cannot round-trip are not silently lost. A world with
  such fields needs a backup and a compatible migration or repair before progress
  can resume. This is offline source review, not a dedicated-server runtime test.
