# Persistence Format (`stillwatchingcore_quests`)

- **Storage Location**: Overworld `DimensionDataStorage` (`data/stillwatchingcore_quests.dat`), shared across all dimensions in the world.
- **Schema Version**: `1` (`schema_version` int).
- **Structure**:
  - `schema_version`: `1`
  - `players`: `CompoundTag` keyed by player UUID string
    - `tracked_quest`: optional `ResourceLocation` string
    - `quests`: `CompoundTag` keyed by quest `ResourceLocation`
      - `completed`: boolean
      - `completed_at`: epoch millis (long)
      - `objectives`: `CompoundTag` (`objectiveId -> long`)
      - `claimed_rewards`: `ListTag` of `StringTag`

## Safeguards
- **Future Schema Protection**: If `schema_version > 1`, `QuestSavedData` enters read-only preservation mode and writes back the original `CompoundTag` untouched.
- **Malformed Record Preservation**: Invalid UUIDs, malformed player or quest entries, and malformed known fields trigger read-only mode. A best-effort view can be loaded, but the original root is retained on save and quest mutations are disabled. Back up the world and repair the data before resuming progression. This does not recover an NBT file that Minecraft itself cannot decode.
- **Unrecognized Fields**: Unknown root, player, and parseable quest-record fields also trigger read-only preservation, since this version cannot safely round-trip them. Unparseable quest keys are retained verbatim.
- **Unknown Quest Preservation**: Unparseable or temporarily absent quest records are preserved in `preservedUnknownRecords`.
- **Dirty Marking**: `setDirty()` is called only when authoritative state changes.
