<p align="center"><img src="Assets/04-hero-banner.jpg" alt="Still Watching Core promotional hero artwork" width="100%"></p>

<h1 align="center">Still Watching Core</h1>
<p align="center"><strong>Survival has a purpose. Fear has a progression.</strong></p>
<p align="center">
  <img src="https://img.shields.io/badge/Release-1.1.1-8b2028?style=flat-square" alt="Release 1.1.1">
  <img src="https://img.shields.io/badge/Minecraft-1.20.1-343434?style=flat-square" alt="Minecraft 1.20.1">
  <img src="https://img.shields.io/badge/Loader-Forge-d58b43?style=flat-square" alt="Forge">
  <img src="https://img.shields.io/badge/Java-17-343434?style=flat-square" alt="Java 17">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache--2.0-343434?style=flat-square" alt="Apache-2.0"></a>
</p>
<p align="center">
  <a href="StillWatchingCore/"><strong>Source</strong></a> ·
  <a href="StillWatchingCore/CHANGELOG.md">Changelog</a> ·
  <a href="https://github.com/SoumyajitXD/Still-Watching-Core/releases/tag/v1.1.1">GitHub Release</a> ·
  <a href="https://www.curseforge.com/minecraft/mc-mods/still-watching-core">CurseForge</a> ·
  <a href="https://www.curseforge.com/minecraft/modpacks/still-watching">Still Watching Modpack</a> ·
  <a href="https://github.com/SoumyajitXD/Still-Watching-Core/issues">Report an Issue</a>
</p>

---

## Operation Nightfall — V1.1.1

**Still Watching Core** is the native quest, progression and support-systems mod for the Still Watching horror-survival universe, developed by **SoumyajitXD** for Minecraft Java Edition 1.20.1 / Forge.

V1.1.1 (Operation Nightfall) is the current stable maintenance release for Minecraft 1.20.1 / Forge 47.4.32. It carries forward the **256-quest, eight-chapter** Survivor's Archive and adds the official lossless project logo, an extended Midnight Lurker 3.3.7 compatibility guard for Forge 47.4.32, and targeted client/server allocation reductions.

<p align="center"><img src="Assets/05-release-v1.1.0.jpg" alt="Still Watching Core V1.1.0 campaign artwork, introduced with the Expanded Archive update" width="100%"></p>

| Campaign | V1.0.1 | V1.1.0 |
| --- | ---: | ---: |
| Quests | 128 | **256** |
| Chapters | 4 | **8** |
| Quests per chapter | 32 | **32** |
| Native quest engine | Yes | Yes |
| FTB Quests dependency | No | No |

> The images in `Assets/` are promotional artwork, not proof of actual Minecraft gameplay or an exact depiction of the Archive interface.

## The Survivor's Archive

<p align="center"><img src="Assets/06-survivors-archive.jpg" alt="Promotional artwork for the Survivor's Archive" width="100%"></p>

Press **J** (rebindable) in-game to open an interactive quest book with connected objectives, prerequisites, chapter navigation, graph pan and zoom, search, a quest-detail panel, a tracked-quest HUD and completion notifications. Complete objectives by playing; progress is saved per world and rewards are server-validated with duplicate-claim protection.

### Eight chapters, 256 quests

<p align="center"><img src="Assets/08-campaign-progression.jpg" alt="Promotional artwork representing eight-chapter campaign progression" width="100%"></p>

Every chapter contains 32 quests:

1. **First Night, No Excuses**
2. **Beyond the Darkness**
3. **Overworld Control Room**
4. **Fortress of the Living**
5. **Nether Logistics Department**
6. **Into the Inferno**
7. **The Final Horizon**
8. **Endgame Receipts**

All 128 V1.0.1 quest identifiers are retained, with 128 additional quests. For release-by-release details, see the [changelog](StillWatchingCore/CHANGELOG.md).

## Native quest engine

<p align="center"><img src="Assets/07-native-quest-engine.jpg" alt="Promotional artwork illustrating Still Watching Core's native quest engine" width="100%"></p>

Still Watching Core implements its own quest framework rather than relying on FTB Quests, FTB Library, FTB Teams or Architectury. Its server-authoritative systems include:

- **Eleven objective types** for inventory, equipment, kills, crafting, smelting, dimension visits, advancements, block placement/breaking, interactions and survival.
- **Data-driven quest definitions** with prerequisite validation, event-driven detection and connected progression.
- **Persistent player progression**, migration safeguards, duplicate-claim protection and validated reward delivery.
- **Native client/server synchronization** and an integrated Archive and tracked-quest HUD.
- **Indexed lookups and bounded snapshot caches** for selected objective and migration operations.

## Quiet Arrival and compatibility

The V1.1.0 campaign foundation refined visual-effects accessibility acknowledgement, Voice Chat setup reminders and pack-specific Quiet Arrival message handling. These systems remain part of V1.1.1; essential player chat and meaningful diagnostics should remain visible.

V1.1.1 extends the exact-version Midnight Lurker **3.3.7** / Forge **47.4.32** compatibility mitigation to the inspected equipment-cache ownership path. The guard verifies the expected bytecode and installed handler, and fails closed with a diagnostic on unknown or malformed environments.

Targeted compatibility fixes are not a promise that every external horror mod issue is resolved. Disputed Valhelsia Structures (C4) and Anomaly Rephased (C5) replacement resources remain excluded. See [Known Issues](StillWatchingCore/KNOWN_ISSUES.md) and [Third-Party Notices](StillWatchingCore/THIRD-PARTY-NOTICES.md).

## The Still Watching universe

<p align="center"><img src="Assets/09-still-watching-ecosystem.jpg" alt="Promotional artwork representing the Still Watching horror-survival ecosystem" width="100%"></p>

**Still Watching** is the horror-survival modpack; **Still Watching Core** supplies its native progression and support systems. Core does *not* bundle the entire horror-mod ecosystem.

[Explore the Still Watching modpack](https://www.curseforge.com/minecraft/modpacks/still-watching).

## Installation and upgrades

| Requirement | V1.1.1 |
| --- | --- |
| Minecraft | **Java Edition 1.20.1** |
| Mod loader | **Forge 47.x** (built and verified against **47.4.32**) |
| Java | **17** |
| FTB Quests / Architectury | **Not required** |
| Multiplayer | Matching Core version on client and server |

1. Stop the client or server and **back up your world**, especially `world/data/stillwatchingcore_quests.dat`.
2. Remove any older Still Watching Core JAR from `mods/`.
3. Install `StillWatchingCore-1.1.1.jar` from the official distribution, using matching versions on both sides in multiplayer.
4. Launch Minecraft and press **J** to open the Archive.

Existing V1.0.0/V1.0.1 quest IDs and progression are preserved by the documented upgrade path. Do not downgrade to 1.0.x without restoring a pre-upgrade world backup.

Read [Installation](StillWatchingCore/INSTALLATION.md), [Upgrade Guide](StillWatchingCore/UPGRADE_GUIDE.md) and [Rollback](StillWatchingCore/ROLLBACK.md).

## Release engineering and documentation

The [V1.1.1 release engineering report](StillWatchingCore/RELEASE_REPORT.md) records **133 passing tests across 42 JUnit suites**, with zero failures, errors or skipped tests. Manual runtime testing passed on the behavior-equivalent `1.1.1-rc.1` candidate; the final `1.1.1` JAR was built and offline-verified, but was not separately launched in Minecraft.

The stable [V1.1.1 GitHub Release is published](https://github.com/SoumyajitXD/Still-Watching-Core/releases/tag/v1.1.1). The CurseForge project page is linked separately above.

- [Source and developer README](StillWatchingCore/README.md)
- [Changelog](StillWatchingCore/CHANGELOG.md)
- [Release Notes](StillWatchingCore/RELEASE_NOTES.md)
- [Release Report](StillWatchingCore/RELEASE_REPORT.md)
- [Validation](StillWatchingCore/VALIDATION.md)
- [Known Issues](StillWatchingCore/KNOWN_ISSUES.md)
- [Assets](Assets/)
- [CurseForge description HTML](curseforge-description.html)

Build with Java 17 and the included wrapper from `StillWatchingCore/`:

```powershell
.\gradlew.bat clean check --no-daemon --no-configuration-cache --no-build-cache --rerun-tasks --max-workers=2
```

## Support and license

Report reproducible problems at the [issue tracker](https://github.com/SoumyajitXD/Still-Watching-Core/issues), including the Minecraft, Forge and Core versions, reproduction steps and relevant sanitized logs.

Original project contributions are licensed under [Apache-2.0](LICENSE); third-party content retains its own terms. See [provenance](StillWatchingCore/ASSET-PROVENANCE.md) and [notices](StillWatchingCore/THIRD-PARTY-NOTICES.md). Still Watching Core is not affiliated with Mojang Studios or Microsoft.

<p align="center"><img src="Assets/03-wordmark.jpg" alt="Still Watching Core wordmark" width="75%"></p>
<p align="center"><strong>THE WORLD IS STILL WATCHING.</strong></p>
