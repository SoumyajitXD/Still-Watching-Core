/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardType;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure JSON parser for Still Watching Core chapter and quest definitions.
 * Enforces schema versioning, strict field names, and bounded primitive values.
 */
public final class QuestDefinitionParser {
    private static final Set<String> CHAPTER_KEYS = Set.of(
            "schema_version", "id", "order_index", "title", "subtitle", "icon",
            "motif_texture", "banner_texture"
    );

    private static final Set<String> QUEST_KEYS = Set.of(
            "schema_version", "id", "chapter", "title", "subtitle", "description", "icon",
            "dependencies", "dependency_mode", "objectives", "rewards", "layout",
            "optional", "hidden", "major_milestone", "legacy_id"
    );

    private static final Set<String> OBJECTIVE_KEYS = Set.of(
            "id", "type", "count", "target", "consume", "label",
            "item", "items", "item_tag", "potion", "min_enchant_level",
            "entity", "entities", "entity_tag", "hostile_policy", "night_only",
            "dimension", "block", "block_tag", "advancement",
            "slot", "equipment_slots", "action", "any_item", "duration_ticks"
    );

    private static final Set<String> REWARD_KEYS = Set.of(
            "id", "type", "item", "count", "amount"
    );

    private QuestDefinitionParser() {}

    public static ChapterDefinition parseChapter(String jsonText, String sourceName) {
        JsonObject obj = parseObject(jsonText, sourceName);
        rejectUnknownKeys(obj, CHAPTER_KEYS, sourceName);
        requireSchemaVersion(obj, sourceName);

        ResourceLocation id = requireRl(obj, "id", sourceName);
        int orderIndex = obj.has("order_index") ? obj.get("order_index").getAsInt() : 0;
        String title = requireString(obj, "title", 128, sourceName);
        String subtitle = optionalString(obj, "subtitle", 512, "");
        QuestIcon icon = parseIcon(requireObject(obj, "icon", sourceName), sourceName);
        ResourceLocation motif = optionalRl(obj, "motif_texture", sourceName);
        ResourceLocation banner = optionalRl(obj, "banner_texture", sourceName);

        return new ChapterDefinition(id, orderIndex, title, subtitle, icon, motif, banner);
    }

    public static QuestDefinition parseQuest(String jsonText, String sourceName) {
        JsonObject obj = parseObject(jsonText, sourceName);
        rejectUnknownKeys(obj, QUEST_KEYS, sourceName);
        requireSchemaVersion(obj, sourceName);

        ResourceLocation id = requireRl(obj, "id", sourceName);
        ResourceLocation chapterId = requireRl(obj, "chapter", sourceName);
        String title = requireString(obj, "title", 128, sourceName);
        String subtitle = optionalString(obj, "subtitle", 256, "");
        String description = optionalString(obj, "description", 2048, "");
        QuestIcon icon = parseIcon(requireObject(obj, "icon", sourceName), sourceName);

        List<ResourceLocation> dependencies = parseRlList(obj, "dependencies", sourceName, 64);
        DependencyMode depMode = DependencyMode.parse(optionalString(obj, "dependency_mode", 32, "all"));

        JsonArray objArray = requireArray(obj, "objectives", sourceName, 32);
        List<ObjectiveDefinition> objectives = new ArrayList<>(objArray.size());
        for (int i = 0; i < objArray.size(); i++) {
            JsonElement elem = objArray.get(i);
            if (!elem.isJsonObject()) {
                throw new IllegalArgumentException(sourceName + ": objective[" + i + "] must be an object");
            }
            objectives.add(parseObjective(elem.getAsJsonObject(), sourceName + ".objectives[" + i + "]"));
        }

        List<RewardDefinition> rewards = new ArrayList<>();
        if (obj.has("rewards")) {
            JsonArray rewardArray = requireArray(obj, "rewards", sourceName, 16);
            for (int i = 0; i < rewardArray.size(); i++) {
                JsonElement elem = rewardArray.get(i);
                if (!elem.isJsonObject()) {
                    throw new IllegalArgumentException(sourceName + ": reward[" + i + "] must be an object");
                }
                rewards.add(parseReward(elem.getAsJsonObject(), sourceName + ".rewards[" + i + "]"));
            }
        }

        JsonObject layoutObj = requireObject(obj, "layout", sourceName);
        double x = layoutObj.has("x") ? layoutObj.get("x").getAsDouble() : 0.0;
        double y = layoutObj.has("y") ? layoutObj.get("y").getAsDouble() : 0.0;
        double size = layoutObj.has("size") ? layoutObj.get("size").getAsDouble() : 1.0;
        QuestNodeStyle style = QuestNodeStyle.parse(optionalString(layoutObj, "style", 32, "standard"));
        QuestLayout layout = new QuestLayout(x, y, size, style);

        boolean optional = obj.has("optional") && obj.get("optional").getAsBoolean();
        boolean hidden = obj.has("hidden") && obj.get("hidden").getAsBoolean();
        boolean majorMilestone = obj.has("major_milestone") && obj.get("major_milestone").getAsBoolean();
        String legacyId = obj.has("legacy_id") && !obj.get("legacy_id").isJsonNull()
                ? optionalString(obj, "legacy_id", 64, null) : null;

        return new QuestDefinition(
                id, chapterId, title, subtitle, description, icon,
                dependencies, depMode, objectives, rewards, layout,
                optional, hidden, majorMilestone, legacyId
        );
    }

    private static ObjectiveDefinition parseObjective(JsonObject obj, String sourceName) {
        rejectUnknownKeys(obj, OBJECTIVE_KEYS, sourceName);

        String id = requireString(obj, "id", 64, sourceName);
        ResourceLocation type = normalizeModId(requireRl(obj, "type", sourceName));
        if (!QuestObjectiveType.isRegistered(type)) {
            throw new IllegalArgumentException(sourceName + ": unknown objective type '" + type + "'");
        }

        long target;
        if (obj.has("duration_ticks")) {
            target = obj.get("duration_ticks").getAsLong();
        } else if (obj.has("target")) {
            target = obj.get("target").getAsLong();
        } else if (obj.has("count")) {
            target = obj.get("count").getAsLong();
        } else {
            target = 1L;
        }

        boolean consume = obj.has("consume") && obj.get("consume").getAsBoolean();
        String label = optionalString(obj, "label", 256, "");
        ResourceLocation item = optionalRl(obj, "item", sourceName);
        List<ResourceLocation> items = parseRlList(obj, "items", sourceName, 64);
        ResourceLocation itemTag = optionalRl(obj, "item_tag", sourceName);
        ResourceLocation potion = optionalRl(obj, "potion", sourceName);
        int minEnchantLevel = obj.has("min_enchant_level") ? obj.get("min_enchant_level").getAsInt() : 0;
        ResourceLocation entity = optionalRl(obj, "entity", sourceName);
        List<ResourceLocation> entities = parseRlList(obj, "entities", sourceName, 64);
        ResourceLocation entityTag = optionalRl(obj, "entity_tag", sourceName);
        boolean hostilePolicy = obj.has("hostile_policy") && obj.get("hostile_policy").getAsBoolean();
        boolean nightOnly = obj.has("night_only") && obj.get("night_only").getAsBoolean();
        ResourceLocation dimension = optionalRl(obj, "dimension", sourceName);
        ResourceLocation block = optionalRl(obj, "block", sourceName);
        ResourceLocation blockTag = optionalRl(obj, "block_tag", sourceName);
        ResourceLocation advancement = optionalRl(obj, "advancement", sourceName);
        String slot = optionalString(obj, "slot", 32, null);

        Map<String, ResourceLocation> equipmentSlots = new LinkedHashMap<>();
        if (obj.has("equipment_slots")) {
            JsonElement rawMap = obj.get("equipment_slots");
            if (!rawMap.isJsonObject()) {
                throw new IllegalArgumentException(sourceName + ": equipment_slots must be an object");
            }
            for (var entry : rawMap.getAsJsonObject().entrySet()) {
                ResourceLocation rl = ResourceLocation.tryParse(entry.getValue().getAsString());
                if (rl == null) {
                    throw new IllegalArgumentException(sourceName + ": invalid item id in equipment_slots: " + entry.getValue());
                }
                equipmentSlots.put(entry.getKey().toUpperCase(), rl);
            }
        }

        String action = optionalString(obj, "action", 64, null);
        boolean anyItem = obj.has("any_item") && obj.get("any_item").getAsBoolean();

        return new ObjectiveDefinition(
                id, type, target, consume, label,
                item, items, itemTag, potion, minEnchantLevel,
                entity, entities, entityTag, hostilePolicy, nightOnly,
                dimension, block, blockTag, advancement,
                slot, equipmentSlots, action, anyItem
        );
    }

    private static RewardDefinition parseReward(JsonObject obj, String sourceName) {
        rejectUnknownKeys(obj, REWARD_KEYS, sourceName);

        String id = requireString(obj, "id", 64, sourceName);
        ResourceLocation type = normalizeModId(requireRl(obj, "type", sourceName));
        if (!RewardType.isRegistered(type)) {
            throw new IllegalArgumentException(sourceName + ": unknown reward type '" + type + "'");
        }
        if (RewardType.ITEM.equals(type)) {
            ResourceLocation itemId = requireRl(obj, "item", sourceName);
            int count = obj.has("count") ? obj.get("count").getAsInt() : 1;
            return RewardDefinition.item(id, itemId, count);
        }
        int amount = obj.has("amount") ? obj.get("amount").getAsInt() : 0;
        if (RewardType.XP_POINTS.equals(type)) {
            return RewardDefinition.xpPoints(id, amount);
        }
        return RewardDefinition.xpLevels(id, amount);
    }

    private static QuestIcon parseIcon(JsonObject obj, String sourceName) {
        if (obj.has("texture")) {
            return QuestIcon.texture(requireRl(obj, "texture", sourceName));
        }
        if (obj.has("item")) {
            int count = obj.has("count") ? obj.get("count").getAsInt() : 1;
            return new QuestIcon(QuestIcon.Kind.ITEM, requireRl(obj, "item", sourceName), count);
        }
        throw new IllegalArgumentException(sourceName + ": icon must define 'item' or 'texture'");
    }

    private static JsonObject parseObject(String jsonText, String sourceName) {
        if (jsonText == null || jsonText.isBlank()) {
            throw new IllegalArgumentException(sourceName + ": empty JSON content");
        }
        JsonElement parsed = JsonParser.parseString(jsonText);
        if (!parsed.isJsonObject()) {
            throw new IllegalArgumentException(sourceName + ": root JSON element must be an object");
        }
        return parsed.getAsJsonObject();
    }

    private static void rejectUnknownKeys(JsonObject obj, Set<String> allowed, String sourceName) {
        for (String key : obj.keySet()) {
            if (!allowed.contains(key)) {
                throw new IllegalArgumentException(sourceName + ": unknown field '" + key + "'");
            }
        }
    }

    private static void requireSchemaVersion(JsonObject obj, String sourceName) {
        if (!obj.has("schema_version") || !obj.get("schema_version").isJsonPrimitive()) {
            throw new IllegalArgumentException(sourceName + ": missing integer 'schema_version'");
        }
        int version = obj.get("schema_version").getAsInt();
        if (version != QuestSchemaVersion.CURRENT) {
            throw new IllegalArgumentException(sourceName + ": unsupported schema_version " + version
                    + " (expected " + QuestSchemaVersion.CURRENT + ")");
        }
    }

    private static ResourceLocation normalizeModId(ResourceLocation rl) {
        if ("minecraft".equals(rl.getNamespace()) && !rl.toString().startsWith("minecraft:")) {
            return new ResourceLocation(StillWatchingCore.MODID, rl.getPath());
        }
        return rl;
    }

    private static ResourceLocation requireRl(JsonObject obj, String key, String sourceName) {
        String raw = requireString(obj, key, 256, sourceName);
        ResourceLocation rl = ResourceLocation.tryParse(raw);
        if (rl == null) {
            throw new IllegalArgumentException(sourceName + ": invalid ResourceLocation for '" + key + "': " + raw);
        }
        return rl;
    }

    @Nullable
    private static ResourceLocation optionalRl(JsonObject obj, String key, String sourceName) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            return null;
        }
        String raw = obj.get(key).getAsString();
        if (raw.isBlank()) {
            return null;
        }
        ResourceLocation rl = ResourceLocation.tryParse(raw);
        if (rl == null) {
            throw new IllegalArgumentException(sourceName + ": invalid ResourceLocation for '" + key + "': " + raw);
        }
        return rl;
    }

    private static List<ResourceLocation> parseRlList(JsonObject obj, String key, String sourceName, int maxItems) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            return List.of();
        }
        JsonArray arr = requireArray(obj, key, sourceName, maxItems);
        List<ResourceLocation> list = new ArrayList<>(arr.size());
        for (int i = 0; i < arr.size(); i++) {
            String raw = arr.get(i).getAsString();
            ResourceLocation rl = ResourceLocation.tryParse(raw);
            if (rl == null) {
                throw new IllegalArgumentException(sourceName + ": invalid ResourceLocation in '" + key + "[" + i + "]': " + raw);
            }
            list.add(rl);
        }
        return list;
    }

    private static String requireString(JsonObject obj, String key, int maxLen, String sourceName) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            throw new IllegalArgumentException(sourceName + ": missing required string '" + key + "'");
        }
        String value = obj.get(key).getAsString();
        if (value.isBlank() || value.length() > maxLen) {
            throw new IllegalArgumentException(sourceName + ": field '" + key + "' length must be 1.." + maxLen);
        }
        return value;
    }

    @Nullable
    private static String optionalString(JsonObject obj, String key, int maxLen, @Nullable String defaultValue) {
        if (!obj.has(key) || obj.get(key).isJsonNull()) {
            return defaultValue;
        }
        String value = obj.get(key).getAsString();
        if (value.length() > maxLen) {
            throw new IllegalArgumentException("Field '" + key + "' exceeds max length " + maxLen);
        }
        return value;
    }

    private static JsonObject requireObject(JsonObject obj, String key, String sourceName) {
        if (!obj.has(key) || !obj.get(key).isJsonObject()) {
            throw new IllegalArgumentException(sourceName + ": missing object '" + key + "'");
        }
        return obj.getAsJsonObject(key);
    }

    private static JsonArray requireArray(JsonObject obj, String key, String sourceName, int maxLen) {
        if (!obj.has(key) || !obj.get(key).isJsonArray()) {
            throw new IllegalArgumentException(sourceName + ": missing array '" + key + "'");
        }
        JsonArray arr = obj.getAsJsonArray(key);
        if (arr.size() > maxLen) {
            throw new IllegalArgumentException(sourceName + ": array '" + key + "' exceeds max size " + maxLen);
        }
        return arr;
    }
}
