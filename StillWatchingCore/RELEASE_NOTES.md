# Still Watching Core V1.1.1 ("Operation Nightfall") — Release Notes

**Still Watching Core `1.1.1`** ("Operation Nightfall") is finalized for **Minecraft `1.20.1` | Forge `47.4.32` | Java `17` | Apache-2.0**.

- **CurseForge Release Type:** **Release** (not Beta)
- **Validation Note:** Manual runtime testing passed cleanly on `StillWatchingCore-1.1.1-rc.1.jar` in the full Still Watching Next modpack (Compilium `1.1.0-rc.3`, Oculus `1.8.0`, 11 horror mods, Xaero's, FancyMenu, JEI, TaCZ, Simple Voice Chat). `1.1.1` is a zero-functional-diff version promotion from `1.1.1-rc.1`, built and offline-verified cleanly.

## Highlights

- **Official Project Logo:** Replaced `still-watching-core-logo.png` with a crisp lossless 1024×1024 RGBA PNG (`logoBlur=false` in `META-INF/mods.toml`) with regression coverage in `ReleaseRegressionGatesTest`.
- **Forge `47.4.32` & Midnight Lurker `3.3.7` Isolation Guard:** Updated Forge dependency from `47.4.29` to `47.4.32` and extended the bytecode/handler-verified equipment-cache isolation guard (fail-closed diagnostic on unknown environments).
- **Performance & Memory Hygiene:** Primitive inventory totals for stateful inventory objectives, reused immutable NBT schema-validation key sets, revision-cached completion totals / chapter counts / unclaimed reward availability, and cached chapter/quest text measurements.
- **Full Campaign Preserved:** 256 quests across 8 chapters (`swcore-1`), built-in `c2_watching` datapack, 5 compat modules, zero external FTB/Architectury dependencies.

---

# Still Watching Core V1.1.0 — Release Notes (Previous Release)

**Still Watching Core `1.1.0`** was published as a stable release on 2026-12-20 for **Minecraft 1.20.1 (Forge)**.

## Why V1.1.0 Instead of V1.0.2?

During development, this update was tracked under `V1.0.2-dev.*` checkpoints, concluding with the manually tested **`V1.0.2-dev.7`** build. Because the finished update doubles the native quest campaign and ships substantial UI, persistence, and stability improvements, it has been intentionally promoted to **`V1.1.0`**.

## Highlights

- **256 Quests Across 8 Chapters:** Your entire progression book has doubled from 128 quests (4 chapters) to 256 quests (8 chapters), with 32 quests per chapter and all 128 original V1.0.1 quests preserved.
  - *First Night, No Excuses* (32 quests)
  - *Beyond the Darkness* (32 quests)
  - *Overworld Control Room* (32 quests)
  - *Fortress of the Living* (32 quests)
  - *Nether Logistics Department* (32 quests)
  - *Into the Inferno* (32 quests)
  - *The Final Horizon* (32 quests)
  - *Endgame Receipts* (32 quests)
- **Complete FTB Independence:** No FTB Quests, FTB Library, FTB Teams, or Architectury API required.
- **Safer Integrated-Server Stability:** Adds a version-guarded compatibility mitigation for Midnight Lurker `3.3.7` on Forge `47.4.29` to isolate Stare `FEET` equipment caches from incoming equipment packets.
- **Improved Onboarding & Accessibility:** Explicit visual-effects notice acknowledgement, safer persistence failure handling, and refined Voice Chat setup reminders.
- **Seamless Progression Preservation:** Existing completed quests stay completed and previously claimed rewards cannot be re-claimed when upgrading from `1.0.0`, `1.0.1`, or `1.0.2-dev.*`.

## Quality & Approval Note

The developer manually gameplay-tested and approved **`V1.0.2-dev.7`** in Minecraft. The final **`1.1.0`** JAR was produced offline from the frozen source tree and verified to match `V1.0.2-dev.7` across **503 of 505 archive entries byte-for-byte**, differing solely in the product version metadata (`META-INF/MANIFEST.MF` and `META-INF/mods.toml`).
