# Manual Testing Checklist — Still Watching Core 1.0.1-candidate

> [!NOTE]
> Minecraft was not launched during automated qualification. Execute these stages manually in a disposable test environment with a world backup.
> You do **not** need to replay all 128 quests; focus on the core smoke tests and V1.0.1 remediation regressions below.

## Mandatory Client Smoke Tests

### 1. Launch & World Loading
- [ ] Launch Minecraft `1.20.1` with Forge `47.4.29` (Java 17) and `StillWatchingCore-1.0.1-candidate.jar`.
- [ ] Create and load a new world; verify zero missing-dependency or FTB/Architectury errors.
- [ ] Load a backed-up V1.0.0 world; verify `stillwatchingcore_quests.dat` (schema v1) loads cleanly with existing progress intact.

### 2. Survivor's Archive & Quest Progression
- [ ] Press `J` to open *The Survivor's Archive* and navigate across all 4 chapters (128 total quests).
- [ ] Verify quest unlocking and completion (e.g., `The First Warning`, `Timber Protocol`, or a sample objective).
- [ ] Test quest `[Track]` HUD overlay toggle.
- [ ] Test individual `[Claim]` and `[Claim All]` reward delivery.
- [ ] Verify duplicate-claim protection (cannot re-claim already claimed rewards).
- [ ] Save, quit, and reopen the world; verify quest progress, tracked quest, and claimed state persist.

### 3. Quiet Arrival & Visual-Effects Notice
- [ ] Verify Quiet Arrival startup filtering behaves as configured without suppressing player chat or critical system messages.
- [ ] Reopen the visual-effects notice via the Archive's `?` control.

### 4. Compatibility & Diagnostics (V1.0.1 Remediation)
- [ ] **C1 (`the_knocker`)**: Verify C1 is disabled by default (`compatKnockerTagOverrideEnabled = false`) and does not override `minecraft:enchantable/durability`. Optionally test enabling it explicitly.
- [ ] **C2 (`watching`)**: When `watching` `1.9.x` is present, verify `watching:check` resolves cleanly as a no-op.
- [ ] **Overwatch Diagnostics**: Run `/stillwatchingcore status`, `/stillwatchingcore compatibility`, and `/stillwatchingcore validate` and confirm expected output.
- [ ] **Logs (C4/C5 Removal)**: Inspect `latest.log` / `debug.log` for any unexpected errors caused by the removal of C4 (`c4_valhelsia`) and C5 (`c5_anomaly`).

## Additional Dedicated-Server & Oculus Testing (Recommended)
- [ ] **Dedicated Server**: Start a Forge `1.20.1-47.4.29` dedicated server with `StillWatchingCore-1.0.1-candidate.jar`, connect 2 clients, verify zero client-only classloading errors, and confirm independent per-player progression.
- [ ] **Oculus / Shaders**: Test client rendering of *The Survivor's Archive* and HUD overlays with Oculus enabled.
