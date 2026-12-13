# Quest Definition Schema (`schema_version: 1`)

## Chapters (`data/stillwatchingcore/quests/chapters/*.json`)

Required fields: `schema_version` (`1`), `id` (`ResourceLocation`), `title`, `icon` (`{"item": "..."}` or `{"texture": "..."}`).
Optional fields: `order_index` (int >= 0), `subtitle`, `motif_texture`, `banner_texture`.

## Quests (`data/stillwatchingcore/quests/definitions/**/*.json`)

Required fields:
- `schema_version`: `1`
- `id`: unique `ResourceLocation` (e.g. `stillwatchingcore:timber_protocol`)
- `chapter`: `ResourceLocation` referencing a loaded chapter
- `title`: string (1..128 chars)
- `icon`: `{"item": "<id>", "count": 1}` or `{"texture": "<id>"}`
- `objectives`: non-empty array (max 32) of objective objects
- `layout`: `{"x": double, "y": double, "size": 0.5..3.0, "style": "standard|optional|milestone|boss|hidden|finale"}`

Optional fields: `subtitle`, `description`, `dependencies` (array of `ResourceLocation`), `dependency_mode` (`"all"` or `"any"`), `rewards` (max 16), `optional` (bool), `hidden` (bool), `major_milestone` (bool), `legacy_id` (string).

Unknown fields are rejected by `QuestDefinitionParser`. Failed reloads retain the previous valid `QuestRegistrySnapshot`.
