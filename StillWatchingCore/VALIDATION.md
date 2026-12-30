# Validation Report — Still Watching Core V1.1.1

## Release Scope

- **Minecraft:** `1.20.1`
- **Forge:** `47.4.32` (loader metadata range `[47,)`)
- **Java:** `17`
- **Release:** [V1.1.1 — Operation Nightfall](https://github.com/SoumyajitXD/Still-Watching-Core/releases/tag/v1.1.1)
- **Artifact:** `StillWatchingCore-1.1.1.jar`
- **Artifact size:** `862,091` bytes
- **Artifact SHA-256:** `3dc34ca0f449896275d32fe5456a41bb9b905c57294ecf545c8b3a507f7a666a`

V1.1.1 is a zero-functional-runtime-code-diff version promotion from `1.1.1-rc.1`. It updates the official project logo, Forge target and guarded Midnight Lurker compatibility path, and includes targeted allocation and UI-cache improvements.

## Offline Test Qualification

| Check | Result |
| --- | --- |
| JUnit suites | `42` |
| Tests passed | **`133/133`** |
| Failed | `0` |
| Errors | `0` |
| Skipped | `0` |
| Final artifact | Compiled and offline-verified |

Focused regression coverage includes inventory aggregation, schema-key retention, client progress/reward cache invalidation, equipment compatibility fixtures, and logo PNG integrity.

## Manual Runtime Qualification

The supplied release evidence records manual runtime testing on the behavior-equivalent `StillWatchingCore-1.1.1-rc.1.jar` in the full Still Watching Next modpack with Compilium `1.1.0-rc.3`, Oculus `1.8.0`, 11 horror mods, Xaero's, FancyMenu, JEI, TaCZ, and Simple Voice Chat.

Recorded results:

- All five compatibility modules active.
- Built-in `c2_watching` datapack enabled.
- Native `swcore-1` registry loaded **8 chapters / 256 quests / 0 warnings**.
- Two config factories registered and RAM advisory functioning.
- Clean world save and shutdown with zero Core errors or exceptions.

**Important qualification boundary:** The final `1.1.1` JAR was not separately launched in Minecraft. Runtime evidence is inherited from the zero-functional-diff RC.1 candidate; the final artifact was compiled and offline-verified. This report does not claim direct gameplay testing of the final JAR.

## Campaign & Compatibility Integrity

- **Campaign:** 8 chapters, 256 quests (32 per chapter).
- **Network protocol:** `swcore-1` preserved.
- **Persistence:** Overworld `SavedData` schema `v1` preserved.
- **Migration:** `1.1.0` → `1.1.1` does not require a campaign rewrite or quest reset.
- **Quest framework dependencies:** No FTB Quests, FTB Library, FTB Teams, or Architectury API runtime dependency.
- **Guard behavior:** The Midnight Lurker `3.3.7` equipment-cache guard activates only on the inspected Forge `47.4.32` ownership path and fails closed otherwise.

## Artifact Provenance

The release metadata records that the artifact was built from an archived release tree outside Git `HEAD`; no source commit SHA was recorded. The published artifact is therefore not represented here as reproducible from the current branch head. No two-build reproducibility claim is made for V1.1.1.

See [RELEASE_REPORT.md](RELEASE_REPORT.md) for the release summary and provenance, [RELEASE_NOTES.md](RELEASE_NOTES.md) for the feature list, and [KNOWN_ISSUES.md](KNOWN_ISSUES.md) for remaining limitations.
