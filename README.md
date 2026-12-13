<p align="center">
  <img src="Branding/V1.0.0/Heroes/04-github-hero.jpg" alt="Still Watching Core — cinematic project artwork" width="100%">
</p>

<h1 align="center">Still Watching Core</h1>
<p align="center"><strong>Survival has a purpose. Fear has a progression.</strong></p>
<p align="center">
  <img src="https://img.shields.io/badge/Release-1.0.0-8b2028?style=flat-square" alt="Version 1.0.0">
  <img src="https://img.shields.io/badge/Minecraft-1.20.1-343434?style=flat-square" alt="Minecraft 1.20.1">
  <img src="https://img.shields.io/badge/Loader-Forge-d58b43?style=flat-square" alt="Forge">
  <img src="https://img.shields.io/badge/Java-17-343434?style=flat-square" alt="Java 17">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache--2.0-343434?style=flat-square" alt="Apache 2.0"></a>
</p>
<p align="center">
  <a href="Releases/StillWatchingCore-1.0.0.jar?raw=true"><strong>Download V1.0.0</strong></a> ·
  <a href="https://www.curseforge.com/minecraft/modpacks/still-watching">Still Watching Modpack</a> ·
  <a href="https://github.com/SoumyajitXD/Still-Watching-Core/issues">Report an Issue</a>
</p>

---

## A purpose-built foundation for horror survival

**Still Watching Core** is a Minecraft Java Edition mod developed by **SoumyajitXD** for the Still Watching horror-survival universe. It combines an independently implemented quest engine, an interactive Survivor's Archive, persistent progression, targeted compatibility repairs and pack diagnostics.

V1.0.0 is the first release, with a complete native campaign and no FTB Quests dependency. The developer reports a successful final client runtime test.

| 128 quests | 4 campaign chapters | Native quest engine | Persistent progression |
| :---: | :---: | :---: | :---: |
| Connected objectives | Survival milestones | No FTB Quests dependency | Save schema v1 |

*The cinematic images in this README are AI-generated conceptual artwork, not gameplay screenshots or depictions of the actual interface.*

## The Survivor's Archive

<img src="Branding/V1.0.0/Features/06-survivors-archive.jpg" alt="Concept artwork of the Survivor's Archive" width="100%">

The Archive brings objectives, chapter navigation, quest dependencies, progress tracking and rewards into a dedicated in-game interface. Connected objectives guide players through survival preparation, exploration and increasingly demanding challenges.

- **Interactive quest graph:** linked objectives, prerequisites, directional connections and selection highlighting.
- **Chapter navigation:** four chapters containing 128 quest definitions, including optional assignments.
- **Progress tracking:** follow active objectives and receive progression notifications.
- **Rewards:** claim individual or eligible multiple rewards using Claim and Claim All.
- **Responsive interface:** chapter titles, quest details and reward labels adapt to available space.

## Native quest architecture

<img src="Branding/V1.0.0/Features/07-native-quest-engine.jpg" alt="Concept artwork representing the native quest engine" width="100%">

The quest engine is owned by Still Watching Core, rather than delegated to an external quest framework.

| Subsystem | Responsibility |
| --- | --- |
| Quest definitions | Data-driven chapters, objectives, prerequisites and rewards |
| Objective detection | Event-driven gameplay progression |
| Progression engine | Dependency evaluation, unlocking and completion |
| Persistence | Versioned player progression stored across sessions |
| Networking | Client/server synchronization and server-authoritative operations |
| Reward service | Validated claims, duplicate-claim protection and inventory rollback safeguards |
| Archive and HUD | Quest navigation, tracking and notifications |

The V1.0.0 build report records a successful FTB-independence gate with no FTB or Architectury references in the packaged JAR. This does not mean every optional pack integration can function without its corresponding third-party mod.

## Quiet Arrival

Quiet Arrival reduces known, nonessential startup messages in the intended modpack environment while preserving ordinary player chat, security warnings, advancements, death messages and unrecognized system messages.

It uses official configuration where available, narrowly scoped filtering where necessary, and a dedicated visual-effects notice that can be reopened through the Archive's **?** control. Pack-scoped defaults keep this behavior inactive in unrelated standalone installations.

## Compatibility and diagnostics

V1.0.0 includes built-in, version-gated resource or datapack repairs for specific upstream issues:

| Integration | Repair |
| --- | --- |
| The Knocker (1.5.x) | Durability enchantment tag override for the intended pack |
| Watching (1.9.x) | Invalid function replaced by a valid no-op |
| Valhelsia Structures (1.1.x) | Missing stripped lapidified jungle post model resources |
| Anomaly Rephased (2.0.x) | Incorrect torch particle texture namespace |

These repairs are narrowly targeted, not a blanket compatibility guarantee. The Knocker tag override may affect other contributors to that tag in different modpacks. Third-party archives are not modified.

Overwatch diagnostics and the `/stillwatchingcore status`, `compatibility` and `validate` commands support troubleshooting.

## Installation

| Requirement | V1.0.0 |
| --- | --- |
| Minecraft | Java Edition 1.20.1 |
| Mod loader | Forge |
| Developer test environment | Forge 47.4.29 |
| Java | 17 |
| FTB Quests | Not required |

1. Install Minecraft 1.20.1 with the appropriate Forge version and Java 17.
2. Download [StillWatchingCore-1.0.0.jar](Releases/StillWatchingCore-1.0.0.jar?raw=true).
3. Place the JAR in the instance's `mods` directory. Remove older development versions to avoid duplicate mod IDs.
4. For Still Watching pack-specific integrations, use the corresponding pack configuration and installation guidance.
5. Back up existing worlds before upgrading.

The full Still Watching horror experience requires its associated modpack. Core itself does not supply the entire horror-mod ecosystem. Dedicated-server and Oculus-specific runtime coverage has not been established by the available release evidence.

## Release and validation status

| Qualification | V1.0.0 status |
| --- | --- |
| Clean Gradle build | Passed (developer build report) |
| Automated tests | 52/52 passed across 18 suites |
| FTB-independence verification | Passed |
| Resource validation | No reported errors or warnings |
| Final manual client runtime test | Passed, developer-reported |
| Dedicated-server runtime test | Not independently established |
| Oculus-specific runtime test | Not independently established |

Known upstream limitations include an invalid animation resource filename in The Man from the Fog and missing sound assets in the TZP resource pack. V1.0.0 does not claim to repair those issues.

No measured FPS improvement or universal mod compatibility is claimed.

## Repository and development

- [Release files](Releases/) — downloadable builds.
- [Project source directory](StillWatchingCore/) — designated location for source publication.
- [Branding](Branding/V1.0.0/) — official project artwork.
- [License](LICENSE) — Apache License 2.0.

The source publication is handled separately from the release binary. Once the buildable source is available in the source directory, use Java 17 and the included Gradle wrapper to build it:

```bash
cd StillWatchingCore
./gradlew clean build --no-daemon
```

On Windows, use `gradlew.bat clean build --no-daemon` from that directory. Refer to the source-directory documentation for build and validation details when published.

## The Still Watching universe

<img src="Branding/V1.0.0/Promotion/14-still-watching-universe.jpg" alt="Still Watching universe concept artwork" width="100%">

**Still Watching — The world you fear.**  
**Still Watching Core — The journey you endure.**

[Explore the Still Watching modpack](https://www.curseforge.com/minecraft/modpacks/still-watching).

## Support and contributions

Report reproducible problems through the [GitHub issue tracker](https://github.com/SoumyajitXD/Still-Watching-Core/issues). Include the exact mod, Minecraft and Forge versions, reproduction steps, relevant logs and other installed mods where applicable. Remove private information before sharing logs.

## License

Original project contributions are licensed under the [Apache License 2.0](LICENSE). Third-party material remains subject to its applicable licensing and attribution requirements.

Copyright © 2026 Soumyajit Biswas.

Still Watching Core is an independent community project and is not affiliated with or endorsed by Mojang Studios or Microsoft.

---

<p align="center"><strong>THE WORLD IS STILL WATCHING.</strong></p>
<p align="center"><img src="Branding/V1.0.0/Promotion/18-end-banner.jpg" alt="The world is still watching" width="100%"></p>
