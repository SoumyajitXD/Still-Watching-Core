# Upgrade Guide — Still Watching Core V1.1.1

## Supported Upgrade Paths

| From Version | Support Status | Progression & Reward Behavior |
| --- | --- | --- |
| `1.0.0` / `1.0.1` | Supported | All 128 original quest IDs are preserved. Completed quests remain completed, legacy rewards are protected against duplicate claiming, and the expanded quests remain available through their prerequisites. |
| `1.0.2-dev.*` | Supported | Completed quest progress and individual reward-claim records are preserved by the documented migration path. |
| `1.1.0` | Supported (No-Op Migration) | The `SavedData` schema (`v1`) and campaign revision are unchanged. Upgrading to `1.1.1` does not require campaign rewrites or quest resets. |

## Step-by-Step Upgrade Procedure

1. Close Minecraft / stop the dedicated server cleanly.
2. Create a full backup of your world directory, including `world/data/stillwatchingcore_quests.dat`.
3. Remove any previous `StillWatchingCore-*.jar` from `mods/`.
4. Install `StillWatchingCore-1.1.1.jar` into `mods/` on **both client and server**.
5. Launch the game or server and verify `/stillwatchingcore status` reports 8 chapters and 256 quests.

## Downgrade Limitations

- Downgrading a world saved under `1.1.x` back to `1.0.0` or `1.0.1` is **not recommended** without restoring your pre-upgrade backup. Older builds only define 128 quests and 4 chapters, so progress entries for the 128 additional quests will not be recognized by older versions.
- Although `1.1.0` and `1.1.1` retain the same schema and campaign revision, do not assume a downgrade is supported. Restore a backup if you need to roll back.
