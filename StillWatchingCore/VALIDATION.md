# Validation Report — Still Watching Core V1.1.0

## Environment

- **OS:** Windows 11 Home Single Language (25H2) x86_64
- **Java Toolchain / Build & Test Runtime:** Eclipse Adoptium OpenJDK `17.0.17+10` (`C:\Program Files\Eclipse Adoptium\jdk-17.0.17.10-hotspot`)
- **Gradle Wrapper:** `9.6.1`
- **Minecraft Target:** `1.20.1`
- **Forge Target:** `47.4.29` (metadata range `[47,)`)
- **Gameplay Execution Policy:** **Minecraft was NEVER launched during this release qualification.** Manual gameplay approval originates from the developer's prior manual testing of `V1.0.2-dev.7`.

## Build & Automated Test Qualification

Exact command executed twice independently (Build 1 and Build 2):

```powershell
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-17.0.17.10-hotspot"
$env:Path="$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat clean check --no-daemon --no-configuration-cache --no-build-cache --rerun-tasks --max-workers=2
```

| Check | Build 1 | Build 2 |
| --- | --- | --- |
| Exit code | `0` | `0` |
| Duration | `52s` | `54s` |
| Actionable tasks | `12 executed` | `12 executed` |
| Compiler warnings | `77` (Forge 1.20.1 deprecation/removal) | `77` (Forge 1.20.1 deprecation/removal) |
| `:verifyCampaignLock` | PASS | PASS |
| `:test` (JUnit 5) | **122/122 passed** (41 suites, 0 failed, 0 errors, 0 skipped) | **122/122 passed** (41 suites, 0 failed, 0 errors, 0 skipped) |
| `:verifyNoFtbReferences` | PASS (0 references) | PASS (0 references) |
| `:verifyPackagingAndLicensing` | PASS (8 chapters, 256 quests, max class major `61`) | PASS (8 chapters, 256 quests, max class major `61`) |
| Artifact size | `1,004,368` bytes | `1,004,368` bytes |
| Artifact SHA-256 | `20096ad0ab40818bca9c0b84a93fb726d5a0f9f34d7aeb80dbfe7c98b22a4778` | `20096ad0ab40818bca9c0b84a93fb726d5a0f9f34d7aeb80dbfe7c98b22a4778` |

## Reproducibility

Build 1 and Build 2 are **byte-for-byte identical** (`1,004,368` bytes, identical SHA-256 `20096ad0ab40818bca9c0b84a93fb726d5a0f9f34d7aeb80dbfe7c98b22a4778`, 0 entry differences, 0 content differences).

## Dev.7-to-V1.1.0 Behavioral Equivalence

- Compared `development/V1.0.2-dev.7/StillWatchingCore-1.0.2-dev.7.jar` (`1,004,379` bytes, SHA-256 `a6c9c16fbec8e5633afb4d8000209303e887c46b4a07b0d1e61bd83931b9e33b`) against `stillwatchingcore-1.1.0.jar` (`1,004,368` bytes).
- **503 / 505 file entries are byte-for-byte identical** (all 152 compiled `.class` files, all 8 chapters, all 256 quests, all localization, textures, Mixin configs, refmap, licenses, and notices).
- **2 expected version-metadata differences:** `META-INF/MANIFEST.MF` and `META-INF/mods.toml` (`1.0.2-dev.7` -> `1.1.0`).
- **0 unexpected differences, 0 added entries, 0 removed entries.**

## Quest Catalogue Qualification

- **Chapters:** `8` (0 duplicates)
- **Quests:** `256` (32 per chapter, 0 duplicates)
- **Root quests:** `5`
- **Unreachable quests:** `0`
- **Unresolved chapter / prerequisite references:** `0`
- **Circular dependency edges:** `0`
- **Malformed objectives / rewards / invalid coordinates / missing localization keys:** `0`
- **Baseline delta vs `StillWatchingCore-1.0.1.jar`:** `128/128` preserved, `0` removed, `128` added.

## Persistence & Upgrade Safety

- `QuestMigrationService.CAMPAIGN_REVISION` remains `"v1.0.2-dev.4"` and `SavedData` schema remains `v1`, decoupled from `mod_version`.
- Upgrades from `V1.0.2-dev.7` to `V1.1.0` are strict no-ops for migration.
- Upgrades from `V1.0.0`, `V1.0.1`, and `V1.0.2-dev.3` are covered by the passing JUnit 5 migration and reward-safety suites.

## Independent Archive Integrity Check

- ZIP CRC test: PASS (`corrupt_entry: null`)
- Duplicate entries: `0`
- Invalid paths: `0`
- File entries: `505` (`152` `.class` files)
- Max classfile major version: `61` (Java 17)
- Packaged chapters / quests: `8` / `256`
- Note: Using `--offline` with Gradle caused ForgeGradle's Mavenizer task `downloadLauncherManifest` to refuse execution (`Offline mode is enabled`); subsequent standard offline-safe `clean check` runs without launching Minecraft succeeded cleanly in 52s and 54s.
