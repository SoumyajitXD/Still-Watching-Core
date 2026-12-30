# Installation Guide — Still Watching Core V1.1.1

## Requirements

- **Minecraft:** `1.20.1`
- **Mod Loader:** Minecraft Forge `[47,)` (built and verified against Forge `47.4.32`)
- **Java:** Java `17`
- **Required External Dependencies:** None
- **Environment:** Required on **both client and server** for multiplayer (`swcore-1` network protocol)

## Fresh Installation

1. Install **Minecraft 1.20.1** with **Forge 47.4.32** (or a compatible Forge `47.x` build) running on **Java 17**.
2. Download `StillWatchingCore-1.1.1.jar` from the [official GitHub release](https://github.com/SoumyajitXD/Still-Watching-Core/releases/tag/v1.1.1).
3. Place the JAR in your `mods/` folder and verify that no older `StillWatchingCore-*.jar` remains.
4. Launch Minecraft. Press **`J`** (configurable in Controls) to open *The Survivor's Archive*.
5. Run `/stillwatchingcore status` and confirm that the campaign reports **8 chapters / 256 quests**.

## Upgrading from Previous Versions

1. Stop your Minecraft client and/or server cleanly.
2. Back up your world save, especially `world/data/stillwatchingcore_quests.dat`.
3. Remove the previous `StillWatchingCore-*.jar` from `mods/`.
4. Install `StillWatchingCore-1.1.1.jar`. In multiplayer, install the matching version on **both client and server**.
5. Start the client/server and verify `/stillwatchingcore status` reports 8 chapters and 256 quests.

Upgrades from `1.0.0`, `1.0.1`, `1.0.2-dev.*`, and `1.1.0` preserve completed quests and prevent duplicate reward claims. The `1.1.0` → `1.1.1` upgrade keeps the same `SavedData` schema and campaign revision.

## Optional Integrations & Compatibility

- **FTB Quests / Library / Teams / Architectury:** Not required and not used.
- **Midnight Lurker (`3.3.7`):** The guarded equipment-cache isolation path activates on the inspected Forge `47.4.32` / Midnight Lurker `3.3.7` combination. Unknown or malformed environments fail closed with a diagnostic rather than attempting an unverified injection.
- **Voice Chat / Visual Effects Notice:** Optional onboarding reminders function safely with or without third-party voice chat mods present.
