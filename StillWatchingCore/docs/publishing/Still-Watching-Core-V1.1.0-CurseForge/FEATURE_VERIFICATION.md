# Feature verification — V1.1.0

Local HEAD `79e33f6c850ed0fe5ea32f3bf715004e612de946`; public pin `d127b06e283b642b5b45f9c4cc05d7c01d0874c8`. Local and downloaded public release JAR bytes match (`20096ad0ab40818bca9c0b84a93fb726d5a0f9f34d7aeb80dbfe7c98b22a4778`). ZIP CRC passed for both V1.1.0 and V1.0.1. The final JAR identifies mod version 1.1.0. Direct JSON inventory: 128 original quests, 256 final quests, 128 added, zero original IDs removed. Each chapter contains 32 quests. 128 original quests have changed reward arrays in the final JAR (direct comparison). For example, `backup_plan` changes from 25 XP to 12 coal, 12 torches and 40 XP. `crafting_braincell` changes from 16 planks and four torches to eight planks, four torches and 15 XP.

## Claims and evidence

| Claim | Local evidence (Java names relative to `src/main/java/com/soumyajitxd/stillwatchingcore/`) |
|---|---|
| Campaign and chapter names | `src/main/resources/data/stillwatchingcore/quests/chapters/*.json`, `definitions/**/*.json`, both release JARs |
| J, search, filters, pan, zoom, fit, rewards | `client/ClientBootstrap.java`, `client/screen/QuestBookScreen.java` (StateFilter, searchBox, viewport logic, Claim All), `client/render/QuestGraphMath.java` |
| Tracking and notifications | `QuestHudOverlays.java`, `QuestNotificationQueue.java`, `StillWatchingConfig.java` |
| Native event-driven objectives and dependencies | `QuestGameplayEvents.java`, `NativeObjectiveEvaluator.java`, `QuestProgressionEngine.java`, `QuestRegistrySnapshot.java`, `QuestDefinitionValidator.java` |
| Persisted per-player data and reward protection | `QuestSavedData.java`, `QuestMigrationService.java`, `QuestRewardService.java`, `QuestNbtCodec.java`; release upgrade guide |
| Synchronization | `StillWatchingNetwork.java`, `S2CSyncDefinitionsPacket.java`, `S2CSyncPlayerProgressPacket.java`, `S2CProgressDeltaPacket.java` |
| Scoped optimization | `QuestRegistrySnapshot.java` indexed dispatch, `ArchiveGraphCache.java`, `QuestMigrationService.java`, `QuestProgressRecord.java`; finalized changelog |
| Quiet Arrival, advisory and Voice Chat | `QuietArrivalClientService.java`, `QuietArrivalFilter.java`, `VisualEffectsNoticeState.java`, `StillWatchingConfig.java`; finalized changelog |
| Compatibility | `LurkerEquipmentMixinPlugin.java`, `StareArmorCacheMixin.java`, `KNOWN_ISSUES.md` (exact Forge 47.4.29 / Midnight Lurker 3.3.7 condition) |
| Diagnostics and config | `StillWatchingCommands.java`, `OverwatchDiagnostics.java`, `StillWatchingConfig.java` |
| Requirements and FTB independence | Final JAR `META-INF/mods.toml`, `INSTALLATION.md`, `RELEASE_REPORT.md`, `releases/V1.1.0/VALIDATION.md` |

## Chapter records from the release JAR

- First Night, No Excuses — 32 quests. Find food, make shelter, and hold out until dawn.
- Beyond the Darkness — 32 quests. Descend for iron, arm up, and face what hunts at night.
- Overworld Control Room — 32 quests. Build supply lines, chart the surface, and unlock deeper mining.
- Fortress of the Living — 32 quests. Protect settlements, patrol hostile ground, and prepare the portal.
- Nether Logistics Department — 32 quests. Secure the crossing, source supplies, and prepare for infernal expeditions.
- Into the Inferno — 32 quests. Raid fortresses and bastions, brew for survival, and bring back the eyes.
- The Final Horizon — 32 quests. Find the stronghold, reach the End, and push past the dragon.
- Endgame Receipts — 32 quests. Build the final arsenal, defeat the Wither, and prove what you brought home.

## Qualification boundaries

The finalized `RELEASE_NOTES.md`, `RELEASE_REPORT.md`, `CHANGELOG.md`, `INSTALLATION.md`, `UPGRADE_GUIDE.md`, `KNOWN_ISSUES.md`, `VALIDATION.md`, `ASSET-PROVENANCE.md`, `THIRD-PARTY-NOTICES.md`, and `NOTICE` establish release provenance and limitations. The release report records 122/122 tests and developer gameplay approval of the Dev.7 baseline; 503 of 505 archive entries were identical after version promotion. These are prior release results, not tests run in this copywriting task. No Minecraft launch or new build was performed. No dedicated-server runtime guarantee is made, no universal crash/compatibility claim, and no FPS metrics are used. Towns and Towers repair tooling is outside the JAR. The older live description's 128-quest, four-chapter count is historical only.
