# Changelog

All notable changes to **Still Watching Core** are documented in this file.

## [1.1.1] - 2026-12-29 ("Operation Nightfall" — Finalized Release)

- **Target:** Minecraft `1.20.1` | Forge `47.4.32` | Java `17` | License: `Apache-2.0`
- **CurseForge Release Type:** **Release** (not Beta)
- **Validation Note:** Manual runtime testing passed cleanly on `StillWatchingCore-1.1.1-rc.1.jar` (all 5 compat modules active, built-in `c2_watching` datapack enabled, native `swcore-1` quest registry loaded 8 chapters / 256 quests / 0 warnings, 2 config factories registered, RAM advisory functioning, clean world save and shutdown with zero Core errors/exceptions). `1.1.1` is a zero-functional-diff version promotion from `1.1.1-rc.1`, built and offline-verified cleanly.

### Added / Changed
- **Official Project Logo:** Replaced `still-watching-core-logo.png` with a lossless 1024×1024 RGBA PNG converted from `01-project-icon.jpg` (`SHA-256: 0ce08bcbaf83ba5c43a26f18a99dca8486324a292ac31c1a7f8575a1e9147e6c`), set `logoBlur=false` in `META-INF/mods.toml`, and added PNG magic-header verification in `ReleaseRegressionGatesTest`.
- **Forge 47.4.32 Support & Midnight Lurker 3.3.7 Guard Extension:** Updated Forge dependency from `47.4.29` to `47.4.32` and extended the narrow Midnight Lurker `3.3.7` equipment-cache isolation guard to the inspected `47.4.32` ownership path with bytecode and handler verification (fail-closed diagnostic on unknown/malformed environments).
- **Performance & Memory Hygiene:** Reused primitive inventory item totals for stateful inventory objectives, reused immutable NBT schema-validation key sets, cached completion totals / chapter counts / unclaimed reward availability per client progress revision, and cached chapter/selected quest text measurements/labels.
- **Version Promotion:** Promoted `mod_version` from `1.1.1-rc.1` to `1.1.1` with zero functional runtime code changes.

## [1.1.0] - 2026-12-19 (Finalized, Ready for Publication)

> **Version Promotion Note:** During development this campaign used `1.0.2-dev.*` identifiers, culminating in the manually approved `1.0.2-dev.7` candidate. Due to the scale of expansion—doubling the quest catalogue from 128 to 256 quests and introducing major stability, compatibility, and UI enhancements—the final stable release is intentionally versioned **`1.1.0`**. Historical development records retain their original `1.0.2-dev.*` identifiers.

### Added
- **Doubled Native Quest Campaign (256 Quests Across 8 Chapters):** Preserved all 128 V1.0.1 quests and added 128 new quests across four additional chapters (32 quests per chapter):
  - Chapter 0: *First Night, No Excuses* (`stillwatchingcore:first_night_no_excuses`) — 32 quests
  - Chapter 1: *Beyond the Darkness* (`stillwatchingcore:beyond_the_darkness`) — 32 quests
  - Chapter 2: *Overworld Control Room* (`stillwatchingcore:overworld_control_room`) — 32 quests
  - Chapter 3: *Fortress of the Living* (`stillwatchingcore:fortress_of_the_living`) — 32 quests
  - Chapter 4: *Nether Logistics Department* (`stillwatchingcore:nether_logistics_department`) — 32 quests
  - Chapter 5: *Into the Inferno* (`stillwatchingcore:into_the_inferno`) — 32 quests
  - Chapter 6: *The Final Horizon* (`stillwatchingcore:the_final_horizon`) — 32 quests
  - Chapter 7: *Endgame Receipts* (`stillwatchingcore:endgame_receipts`) — 32 quests
- **Exact-Version Stare Equipment Cache Isolation:** Added `LurkerEquipmentMixinPlugin` and `stillwatchingcore.equipment.mixins.json` guarded to exact Forge `47.4.29` and Midnight Lurker `3.3.7` builds to detach integrated-server `FEET` comparison caches from incoming equipment packets at the owner-thread publication boundary.
- **Expanded Offline Regression Coverage:** 122 automated JUnit 5 tests across 41 suites covering quest validation, progression, persistence migration, reward safety, networking, UI math, accessibility notices, Voice Chat reminders, and equipment NBT ownership.

### Improved
- **Visual Effects Notice & Accessibility Flow:** Refined explicit acknowledgement persistence and failure handling for visual-effects accessibility notices (`VisualEffectsNoticeState`, `VisualEffectsNoticeScreen`).
- **Voice Chat Setup Reminder:** Fixed first-time Voice Chat setup reminder visibility and repeat-bounding behavior.
- **Quiet Arrival Handling:** Tightened client/server separation and filtering behavior in `QuietArrivalClientService` and `QuietArrivalFilter`.

### Optimized
- **Snapshot-Scoped Indexes & Bounded Caches:** Retained single-entry immutable snapshot fingerprint caching in `QuestMigrationService` and invalidated stale caches cleanly on snapshot replacement.
- **On-Demand Progress Allocation & Map Sizing:** Avoided unnecessary empty per-record maps while preserving live views and NBT schema compatibility.
- **Deterministic Production Archives:** Enabled reproducible file ordering and disabled file timestamps in Gradle archive tasks; disabled FernFlower-only abstract-parameter metadata in renamed production JARs.

### Fixed
- **Integrated-Server Stare `FEET` Equipment Cache Race:** Prevented shared mutable NBT/ItemStack aliasing between incoming equipment packets and the Stare `FEET` comparison cache (exact Forge `47.4.29` + Midnight Lurker `3.3.7`).
- **Persistence Failure Handling:** Improved handling when visual-effects accessibility notice state fails to persist.
- **Build Tooling Recovery:** Restored standard ForgeGradle `7.0.42` + Renamer `1.1.8` build pipeline with explicit Maven Central routing for `org.apache.logging.log4j`.

### Compatibility
- **Midnight Lurker `3.3.7` (with Forge `47.4.29`):** Compatibility mitigation active via guarded Mixin; inactive with a warning on other versions or when Midnight Lurker is absent.
- **FTB Independence:** Verified zero FTB Quests, FTB Library, FTB Teams, or Architectury references in the production JAR.
- **Towns and Towers `1.12` (External Tool Only):** Legacy Allay listener payloads remain upstream issues; a standalone repair utility exists under `tools/TownsAndTowersListenerRepair.java` outside the mod JAR.

### Technical Changes
- Promoted public mod version to `1.1.0` in `gradle.properties` (propagated to `META-INF/mods.toml` and `META-INF/MANIFEST.MF`).
- Preserved internal migration constant `QuestMigrationService.CAMPAIGN_REVISION = "v1.0.2-dev.4"` and Overworld `SavedData` schema `v1` so upgrades from `1.0.2-dev.7` are migration no-ops.
- Verified 338-entry campaign resource lock (`verifyCampaignLock`).

### Upgrade Notes
- Back up your world before upgrading.
- Upgrades from `V1.0.0`, `V1.0.1`, and `V1.0.2-dev.*` preserve completed quests and prevent duplicate reward claims.
- See [UPGRADE_GUIDE.md](UPGRADE_GUIDE.md) for full details.

### Known Limitations
- The Stare equipment cache Mixin guard only activates for exact Forge `47.4.29` and Midnight Lurker `3.3.7`.
- Upstream issues in third-party mods (such as Towns and Towers `1.12` legacy Allay listeners, The Man from the Fog animation naming, and TZP missing sound assets) are not fixed by Still Watching Core.
- See [KNOWN_ISSUES.md](KNOWN_ISSUES.md) for details.

---

## Historical Lineage

### [1.0.2-dev.7] - 2026-12-19 (Manually Approved Behavioral Baseline)
- Final development checkpoint tested and approved by the developer in Minecraft.
- Integrated-server Stare `FEET` cache isolation, exact Forge/Midnight Lurker guards, and 7 focused regressions.
- Preserved 338-entry campaign lock (8 chapters, 256 quests).
- Archived at `development/V1.0.2-dev.7/StillWatchingCore-1.0.2-dev.7.jar`.

### [1.0.1] - 2026-12-13
- Removed 17 disputed C4/C5 compatibility resources; packaged `ASSET-PROVENANCE.md` and `THIRD-PARTY-NOTICES.md`.
- 128 quests across 4 chapters, schema `v1`, zero FTB Quests dependency.
- Archived at `releases/V1.0.1/StillWatchingCore-1.0.1.jar`.

### [1.0.0-dev.2] - 2026-12-12
- Removed all compile-time and runtime reliance on FTB Quests, FTB Library, FTB Teams, and Architectury API.
- Introduced native quest engine, 11 objective types, *The Survivor's Archive* UI, `swcore-1` networking, Overworld `SavedData` persistence, and initial 100-quest book.
