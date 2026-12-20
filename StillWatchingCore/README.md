# Still Watching Core

Official native progression, quest engine, and survival-horror companion mod for **Still Watching** (Minecraft `1.20.1`, Forge `47.4.29`) by **SoumyajitXD**.

## Current Release

**Still Watching Core `1.1.0`** — Finalized and ready for publication.

- **Public artifact:** `stillwatchingcore-1.1.0.jar` (`1,004,368` bytes, SHA-256 `20096ad0ab40818bca9c0b84a93fb726d5a0f9f34d7aeb80dbfe7c98b22a4778`)
- **Behavioral baseline:** Manually approved `1.0.2-dev.7` candidate (503/505 archive entries byte-identical; only version metadata in `META-INF/MANIFEST.MF` and `META-INF/mods.toml` updated)
- **Campaign:** **256 quests across 8 chapters** (32 quests per chapter)
- **Zero external runtime dependencies** (100% independent of FTB Quests, FTB Library, FTB Teams, and Architectury API)

> **Version Promotion Note:** The development campaign used `1.0.2-dev.*` identifiers culminating in `1.0.2-dev.7`. Because the update doubles the quest catalogue (128 to 256 quests) and adds major stability, compatibility, and UI improvements, the final stable release was intentionally promoted to **`1.1.0`**.

## Environment & Requirements

- **Minecraft:** `1.20.1`
- **Mod Loader:** Minecraft Forge `[47,)` (built and verified against `47.4.29`)
- **Java:** `17` (compiled to bytecode major version `61`)
- **Side:** Required on both **client and server** (`swcore-1` protocol)
- **External Runtime Dependencies:** None

## Key Features

- **Native Server-Authoritative Quest Engine:** Data-driven JSON definitions for **8 chapters** and **256 unique quests** under `data/stillwatchingcore/quests/`, with strict validation, cycle detection, atomic reloads, and zero unreachable quests.
- **11 Native Objective Types:** `inventory_count`, `equipment`, `kill_entity`, `craft_item`, `smelt_item`, `visit_dimension`, `advancement`, `place_block`, `break_block`, `interact_action`, and `survive`.
- **The Survivor's Archive UI:** Press `J` (configurable) to open the custom quest book with pan/zoom graph viewport, off-screen culling, search bar, detail panel, tracked quest HUD, chapter navigation, and coalesced completion notifications.
- **Protected Persistence & Migration:** Overworld `SavedData` (`stillwatchingcore_quests`, schema `v1`) with UUID isolation, idempotent migration across campaign revisions, future-schema read-only protection, and pre-delivery inventory-checked item/XP rewards.
- **Stability & Compatibility:** Isolated integrated-server Stare `FEET` equipment-cache ownership for exact Forge `47.4.29` / Midnight Lurker `3.3.7` builds, explicit visual-effects accessibility acknowledgement, Voice Chat setup reminder handling, optional mod detection, and bounded snapshot-scoped caches.
- **Admin Diagnostics:** `/stillwatchingcore status|quests|validate|detectors|player <target>` (permission level 2).

## Documentation

- [CHANGELOG.md](CHANGELOG.md)
- [RELEASE_NOTES.md](RELEASE_NOTES.md)
- [INSTALLATION.md](INSTALLATION.md)
- [UPGRADE_GUIDE.md](UPGRADE_GUIDE.md)
- [KNOWN_ISSUES.md](KNOWN_ISSUES.md)
- [VALIDATION.md](VALIDATION.md)
- [RELEASE_REPORT.md](RELEASE_REPORT.md)
- [ROLLBACK.md](ROLLBACK.md)
- [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md)
- [ASSET-PROVENANCE.md](ASSET-PROVENANCE.md)

## Building from Source

```powershell
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-17.0.17.10-hotspot"
$env:Path="$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat clean check --no-daemon --no-configuration-cache --no-build-cache --rerun-tasks --max-workers=2
```

## License and Attribution

Original Still Watching Core code and original procedural artwork are licensed under the **Apache License, Version 2.0**. See [LICENSE](LICENSE) and [NOTICE](NOTICE). Third-party software and assets retain their own terms; see [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) and [ASSET-PROVENANCE.md](ASSET-PROVENANCE.md).

## Repository

https://github.com/SoumyajitXD/Still-Watching-Core
