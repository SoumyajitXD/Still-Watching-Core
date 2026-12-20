# Rollback Instructions — Still Watching Core V1.1.0

1. Stop the Minecraft client and/or dedicated server.
2. Remove `stillwatchingcore-1.1.0.jar` from `mods/`.
3. Restore your desired previous artifact:
   - To roll back to **`1.0.2-dev.7`**: restore `development/V1.0.2-dev.7/StillWatchingCore-1.0.2-dev.7.jar` (identical schema `v1` and campaign revision `v1.0.2-dev.4`; no world restore required).
   - To roll back to **`1.0.1`**: restore `releases/V1.0.1/StillWatchingCore-1.0.1.jar` **and** restore your pre-upgrade world backup so progress for the 128 new quests is not orphaned.
4. Native progression data (`world/data/stillwatchingcore_quests.dat`) is isolated in its own `SavedData` file and does not modify vanilla world chunks or FTB Quests data.
