# Changelog

## [1.0.1-candidate] - 2026-12-13

### Changed
- **C1 (`c1_knocker`) Opt-In**: Made The Knocker `minecraft:enchantable/durability` whole-tag override disabled by default (`compatKnockerTagOverrideEnabled = false`), requiring explicit user opt-in.
- **Build Portability**: Pinned ForgeGradle (`7.0.42`), Forge Renamer (`1.1.8`), Gradle `9.6.1` distribution SHA-256, and regenerated the official Gradle `9.6.1` wrapper JAR.
- **Documentation & Licensing**: Updated `README.md`, `CHANGELOG.md`, `INSTALLATION.md`, `ROLLBACK.md`, `manual-testing-checklist.md`, `ASSET-PROVENANCE.md`, and `THIRD-PARTY-NOTICES.md` for V1.0.1.

### Removed
- **C4 (`c4_valhelsia`) & C5 (`c5_anomaly`) Repairs**: Removed all 16 disputed C4 Valhelsia Structures post resources and the 1 disputed C5 Anomaly Rephased `unlit_torch.json` resource, along with their `CompatBuiltInPacks.SPECS` registrations. Note: V1.0.0's `1.1.` version-prefix gate for C4 also did not match `valhelsia_structures` `1.20.1-1.1.2` at runtime.

### Preserved
- All 128 quest definitions and 4 campaign chapters preserved byte-for-byte.
- Persistence schema v1 (`stillwatchingcore_quests`) unchanged.
- C2 (`c2_watching`) retained under its `1.9.` version gate.
- C3 and C6 remain known upstream issues.

## [1.0.0] - 2026-12-13

### Changed
- Expanded campaign to 128 quests across 4 chapters with procedural Apache-2.0 textures, Quiet Arrival filtering, visual-effects notice, and Overwatch diagnostics.

## [1.0.0-dev.2] - 2026-12-12

### Removed
- Removed all compile-time and runtime reliance on FTB Quests, FTB Library, FTB Teams, and Architectury API (`FtbQuestsBridge`, Maven repositories, and `mods.toml` dependency entries).

### Added
- **Native Quest Engine**: JSON definition parser (`QuestDefinitionParser`), validator (`QuestDefinitionValidator`), atomic reload manager (`QuestRegistryManager`), and deterministic progression lifecycle (`QuestProgressionEngine`).
- **11 Native Objective Types** and indexed event routing (`QuestGameplayEvents`, `NativeObjectiveEvaluator`, `TimberProtocolDetector`, `HostileContactDetector`, `IronArmorCheckDetector`).
- **Persistence & Rewards**: Overworld `SavedData` (`QuestSavedData`, `QuestNbtCodec` schema v1) and server-authoritative `QuestRewardService` (`item`, `xp_points`, `xp_levels`) with pre-delivery inventory capacity checks.
- **Networking**: Versioned `SimpleChannel` protocol `swcore-1` with bounded codecs, `NetworkDirection` enforcement, and per-player rate limiting.
- **Custom Quest Book UI**: *The Survivor's Archive* (`QuestBookScreen`), tracked quest HUD (`QuestHudOverlays`), coalesced notifications (`QuestNotificationQueue`), and configurable `J` keybind.
- **Complete 100-Quest Book**: Recovered and upgraded all 4 chapters (100 quests) and custom PNG textures from `Still-Watching-Quests-Final`, eliminating all 39 legacy manual checkmarks and known layout/reward defects.
- **Diagnostics & Tests**: Expanded `/stillwatchingcore` command suite and JUnit 5 test suite (`18` tests across definitions, progression, persistence, rewards, networking, UI math, and detector rules).
