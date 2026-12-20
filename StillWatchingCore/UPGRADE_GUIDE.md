# Upgrade Guide — Still Watching Core V1.1.0

## Supported Upgrade Paths

| From Version | Support Status | Progression & Reward Behavior |
| --- | --- | --- |
| `1.0.0` / `1.0.1` | Supported | All 128 original quest IDs are preserved. Completed quests remain completed, legacy rewards are sealed against duplicate claiming, and the 128 new quests become available per their dependencies. |
| `1.0.2-dev.3` | Supported | Individual claimed reward tracking is preserved alongside completed quests. |
| `1.0.2-dev.4` – `1.0.2-dev.7` | Supported (No-Op Migration) | Uses the identical internal `CAMPAIGN_REVISION` (`v1.0.2-dev.4`) and `SavedData` schema (`v1`). Upgrading to `1.1.0` triggers zero migration rewrites or resets. |

## Step-by-Step Upgrade Procedure

1. Close Minecraft / stop the dedicated server cleanly.
2. Create a full backup of your world directory, including `world/data/stillwatchingcore_quests.dat`.
3. Remove any previous `StillWatchingCore-*.jar` from `mods/`.
4. Install `stillwatchingcore-1.1.0.jar` into `mods/` on **both client and server**.
5. Launch the game or server and verify `/stillwatchingcore status` reports 8 chapters and 256 quests.

## Downgrade Limitations

- Downgrading a world saved under `1.1.0` back to `1.0.0` or `1.0.1` is **not recommended** without restoring your pre-upgrade backup. Older builds only define 128 quests and 4 chapters, so progress entries for the 128 new quests will not be recognized by older versions.
- Downgrading from `1.1.0` back to `1.0.2-dev.7` is structurally compatible because both share the identical schema (`v1`), campaign revision (`v1.0.2-dev.4`), and quest definitions.
