# Still Watching Core

Official native progression, quest engine, and survival-horror companion mod for **Still Watching** (Minecraft `1.20.1`, Forge `47.4.29`) by **SoumyajitXD**.

## Overview

Starting in `1.0.0`, Still Watching Core is **100% independent** of FTB Quests, FTB Library, FTB Teams, and Architectury API. It provides its own server-authoritative quest engine, 128-quest horror-survival progression book across 4 chapters, custom investigation-dossier UI, event-driven gameplay detectors, Overworld `SavedData` persistence (schema v1), and versioned Forge networking.

V1.0.1 is the current release version, with revised compatibility configuration and updated resource provenance. The final build report records 53 passing tests across 18 suites, successful FTB-independence and resource validation, and an isolated empty-cache Gradle check. The developer reports successful final manual client runtime testing. Dedicated-server and Oculus-specific runtime qualification are not yet established.

## Environment

- **Minecraft**: `1.20.1`
- **Minecraft Forge**: `47.4.29`
- **Java**: `17`
- **External Runtime Dependencies**: None

## Key Features (`1.0.1`)

- **Native Quest Engine**: Data-driven JSON chapters and 128 unique playable quests across 4 chapters under `data/stillwatchingcore/quests/` with strict schema validation, cycle detection, and atomic reloads.
- **11 Native Objective Types**: `inventory_count`, `equipment`, `kill_entity`, `craft_item`, `smelt_item`, `visit_dimension`, `advancement`, `place_block`, `break_block`, `interact_action`, and `survive` — zero fake confirmation buttons.
- **Custom Quest Book UI**: Press `J` (configurable) to open *The Survivor's Archive* — pan/zoom graph viewport, off-screen culling, distinct node shapes, search bar, detail panel, tracking HUD, and coalesced dossier notifications.
- **Server-Authoritative Persistence & Rewards**: Overworld `SavedData` (`stillwatchingcore_quests`, schema v1) with UUID isolation, future-schema protection, and inventory-capacity-checked item/XP rewards.
- **Compatibility Packs (V1.0.1)**:
  - **C1 (`c1_knocker`)**: Disabled by default (`compatKnockerTagOverrideEnabled = false`). Opt-in replaces the shared `minecraft:enchantable/durability` tag when `the_knocker` `1.5.x` is present.
  - **C2 (`c2_watching`)**: Retained under `watching` `1.9.x` version gate (`check.mcfunction` no-op).
  - **C4 & C5**: Removed in V1.0.1 pending third-party redistribution clearance; C3 and C6 remain known upstream issues.
- **Administrative Diagnostics**: `/stillwatchingcore status|quests|validate|detectors|compatibility|diagnostics|player <target>` (permission level 2).

## Build

Ensure Java 17 is installed and `JAVA_HOME` points to your JDK 17 installation:

```powershell
.\gradlew.bat clean build --no-daemon --max-workers=1 --stacktrace
```

On Linux/macOS:

```bash
./gradlew clean build --no-daemon --max-workers=1 --stacktrace
```

## License and attribution

Original Still Watching Core code and original distributable assets are licensed
under the Apache License, Version 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
Third-party software and assets retain their own terms; see
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md). Asset provenance and rights
must be confirmed before redistribution, as described there.
