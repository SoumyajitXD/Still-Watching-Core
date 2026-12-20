# Installation Guide — Still Watching Core V1.1.0

## Requirements

- **Minecraft:** `1.20.1`
- **Mod Loader:** Minecraft Forge `[47,)` (verified against Forge `47.4.29`)
- **Java:** Java `17`
- **Required External Dependencies:** None
- **Environment:** Required on **both client and server** for multiplayer (`swcore-1` network protocol)

## Fresh Installation

1. Install **Minecraft 1.20.1** with **Forge 47.4.29** (or compatible Forge `47.x`) running on **Java 17**.
2. Place `stillwatchingcore-1.1.0.jar` into your `mods/` folder.
3. Verify no older `StillWatchingCore-*.jar` remains in `mods/`.
4. Launch Minecraft. Press **`J`** (configurable in Controls) to open *The Survivor's Archive*.

## Upgrading from Previous Versions

1. Stop your Minecraft client and/or server.
2. Back up your world save (especially `world/data/stillwatchingcore_quests.dat`).
3. Remove the previous `StillWatchingCore-*.jar` (e.g. `1.0.0`, `1.0.1`, or `1.0.2-dev.*`) from `mods/`.
4. Copy `stillwatchingcore-1.1.0.jar` into `mods/`.
5. Start the client/server. Existing completed quests and claimed reward records are preserved automatically.

## Optional Integrations & Compatibility

- **FTB Quests / Library / Teams / Architectury:** Not required and not used.
- **Midnight Lurker (`3.3.7`):** When Forge `47.4.29` and Midnight Lurker `3.3.7` are both present, Still Watching Core enables an equipment cache isolation Mixin mitigation automatically. On other versions or when absent, the mitigation cleanly deactivates without crashing.
- **Voice Chat / Visual Effects Notice:** Optional onboarding reminders function safely with or without third-party voice chat mods present.
