# Release Engineering Report — Still Watching Core V1.1.1

**Operation:** Nightfall  
**Release date:** 2026-12-30  
**Verdict:** **PUBLISHED STABLE RELEASE — OFFLINE QUALIFICATION COMPLETE**

## 1. Executive Summary

Still Watching Core `1.1.1` is the stable Minecraft `1.20.1` / Forge `47.4.32` / Java `17` release. It is a zero-functional-runtime-code-diff version promotion from `1.1.1-rc.1`, carrying forward the manually tested behavior while adding the official project logo, Forge `47.4.32` support with an extended Midnight Lurker `3.3.7` equipment-cache isolation guard, and targeted client/server allocation reductions.

The release was published on GitHub on 2026-12-30. The final JAR was compiled and offline-verified. It was **not separately launched in Minecraft**; manual runtime qualification is inherited from the behavior-equivalent `1.1.1-rc.1` candidate.

## 2. Final Artifact Metadata

- **GitHub Release:** [Still Watching Core V1.1.1](https://github.com/SoumyajitXD/Still-Watching-Core/releases/tag/v1.1.1)
- **Artifact:** `StillWatchingCore-1.1.1.jar`
- **Size:** `862,091` bytes
- **SHA-256:** `3dc34ca0f449896275d32fe5456a41bb9b905c57294ecf545c8b3a507f7a666a`
- **Mod ID:** `stillwatchingcore`
- **Minecraft / Forge / Java:** `1.20.1` / `47.4.32` / `17`
- **License:** `Apache-2.0` for original project code and procedural assets; third-party components retain their own terms.

**Source provenance:** The release metadata records that the final artifact was built from an archived release tree outside Git `HEAD`. No source commit SHA was recorded for the artifact. Do not treat the published JAR as a commit-addressed or reproducible-from-current-HEAD build.

## 3. Release Changes

- **Official Project Logo:** Replaced the project logo with a lossless 1024×1024 RGBA PNG converted from the approved project icon; `logoBlur=false` keeps the logo crisp in Forge's mod list. A PNG magic-header regression check was added.
- **Forge Compatibility:** Updated the build/dependency target from Forge `47.4.29` to `47.4.32` and extended the narrow Midnight Lurker `3.3.7` `FEET` equipment-cache isolation guard to the inspected `47.4.32` ownership path.
- **Fail-Closed Guarding:** The compatibility path verifies the expected armor-cache setter bytecode and installed handler before enabling the detached stack copy. Unknown or malformed environments do not activate the workaround and receive a concise diagnostic.
- **Allocation Hygiene:** Reuses primitive inventory item totals for stateful inventory objectives and immutable NBT schema-validation key sets across player and quest records.
- **Client UI Caching:** Caches completion totals, chapter completion counts, unclaimed reward availability, and chapter/selected-quest text measurements with revision and lifecycle-aware invalidation.
- **Regression Coverage:** Added focused offline tests for inventory aggregation, schema retention, client progress/reward invalidation, and equipment compatibility fixtures.

The native Survivor's Archive campaign remains unchanged at **8 chapters / 256 quests**. The `swcore-1` wire protocol, Overworld `SavedData` schema `v1`, and internal campaign revision are preserved.

## 4. Build & Test Qualification

- **Automated tests:** **133/133 passed** across **42 JUnit suites**.
- **Failures / errors / skipped:** `0 / 0 / 0`.
- **Final artifact status:** Compiled and offline-verified.
- **Direct gameplay test of final `1.1.1` JAR:** Not performed separately; no claim of direct final-JAR runtime testing is made.

## 5. Manual Runtime Evidence Inherited from RC.1

The release notes record a clean manual runtime session using `StillWatchingCore-1.1.1-rc.1.jar` in the full Still Watching Next modpack with Compilium `1.1.0-rc.3`, Oculus `1.8.0`, 11 horror mods, Xaero's, FancyMenu, JEI, TaCZ, and Simple Voice Chat.

Recorded checks included:

- All five compatibility modules active.
- Built-in `c2_watching` datapack enabled.
- Native `swcore-1` quest registry loaded **8 chapters / 256 quests / 0 warnings**.
- Two config factories registered and the RAM advisory functioning.
- Clean world save and shutdown with zero Core errors or exceptions.

This evidence qualifies the behavior-equivalent RC.1 candidate. It does not convert into a direct runtime test of the final version-promoted JAR.

## 6. Upgrade & Compatibility Notes

- Upgrades from `1.0.0`, `1.0.1`, `1.0.2-dev.*`, and `1.1.0` preserve completed quests and prevent duplicate reward claims.
- `1.1.0` → `1.1.1` retains the same Overworld `SavedData` schema `v1` and campaign revision; no campaign migration or quest reset is intended.
- Install matching Core versions on both client and server in multiplayer.
- Back up the world, especially `world/data/stillwatchingcore_quests.dat`, before upgrading.

The Midnight Lurker compatibility guard only activates on its inspected Forge `47.4.32` / Midnight Lurker `3.3.7` path. It fails closed on unknown or mismatched environments. Third-party warnings and defects remain outside Core's control; see [KNOWN_ISSUES.md](KNOWN_ISSUES.md).

## 7. Campaign, Licensing & Source Integrity

- **Campaign:** 8 chapters, 256 quests, 32 quests per chapter.
- **External quest framework dependencies:** None (no FTB Quests, FTB Library, FTB Teams, or Architectury API runtime dependency).
- **Persistence and network compatibility:** `SavedData` schema `v1` and `swcore-1` preserved.
- **Licensing:** Original project code and procedural assets are Apache-2.0; third-party software and assets retain their respective licenses. See [NOTICE](NOTICE), [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md), and [ASSET-PROVENANCE.md](ASSET-PROVENANCE.md).

---
Report scope: release metadata and qualification evidence documented for V1.1.1. This report does not claim the final JAR was manually launched, nor that the artifact can be reproduced from the current Git HEAD.
