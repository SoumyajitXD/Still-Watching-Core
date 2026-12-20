
/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client;

import com.google.gson.JsonParser;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinitionParser;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ObjectiveTextTest {
    @Test
    void shippedObjectivesHaveDisplayText() throws Exception {
        Path root = Path.of("src/main/resources/data/stillwatchingcore/quests/definitions");
        var language = JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/assets/stillwatchingcore/lang/en_us.json"))).getAsJsonObject();
        var visitedTypes = new HashSet<>();
        var questIds = new HashSet<>();
        var rows = new StringBuilder("quest_id,objective_id,type,quantity,label,source\n");
        try (var files = Files.walk(root)) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                var quest = QuestDefinitionParser.parseQuest(Files.readString(path), path.toString());
                assertTrue(questIds.add(quest.id()), quest.id().toString());
                for (var objective : quest.objectives()) {
                    String label = ObjectiveText.describe(objective);
                    String source = "semantic";
                    if (objective.label().matches("[a-z0-9_-]+(?:[.][a-z0-9_-]+)+")) {
                        assertTrue(language.has(objective.label()), objective.label());
                        label = language.get(objective.label()).getAsString();
                        source = "translation";
                    } else if (!objective.label().isBlank()) {
                        assertEquals(objective.label(), label, quest.id() + "/" + objective.id());
                        source = "custom";
                    }
                    assertFalse(label.isBlank(), quest.id().toString());
                    assertFalse(label.equalsIgnoreCase(objective.id()), quest.id().toString());
                    assertFalse(label.matches(".*[a-z_]+:[a-z_.0-9/]+.*"), label);
                    assertFalse(label.contains(objective.type().getPath()), label);
                    assertTrue(label.chars().anyMatch(Character::isLetter), label);
                    visitedTypes.add(objective.type());
                    rows.append(quest.id()).append(',').append(objective.id()).append(',')
                            .append(objective.type().getPath()).append(',').append(objective.target())
                            .append(",\"").append(label.replace("\"", "\"\"")).append("\",").append(source).append('\n');
                }
            }
        }
        assertEquals(256, questIds.size());
        assertEquals(QuestObjectiveType.ALL_TYPES, visitedTypes);
        var auditPath = System.getenv("STILLWATCHING_OBJECTIVE_AUDIT");
        if (auditPath != null) Files.writeString(Path.of(auditPath), rows, StandardCharsets.UTF_8);
    }

    @Test
    void missingOrTechnicalLabelFallsBackToObjectiveSemantics() {
        Map<String, String> examples = Map.of(
                "orchard_scavenge", "Possess 4 apples",
                "thornbush_rations", "Possess 16 sweet berries",
                "geode_resonance", "Possess 16 amethyst shards",
                "first_scrap", "Smelt 1 netherite scrap");
        for (var entry : examples.entrySet()) {
            String target = entry.getValue();
            String type = target.startsWith("Smelt") ? "smelt_item" : "inventory_count";
            String item = switch (entry.getKey()) {
                case "orchard_scavenge" -> "apple";
                case "thornbush_rations" -> "sweet_berries";
                case "geode_resonance" -> "amethyst_shard";
                default -> "netherite_scrap";
            };
            int count = Integer.parseInt(target.split(" ")[1]);
            for (String brokenLabel : new String[]{"", "o1", "quest.missing.translation"}) {
                String json = """
                        {"schema_version":1,"id":"stillwatchingcore:fixture","chapter":"stillwatchingcore:fixture",
                        "title":"Fixture","icon":{"item":"minecraft:apple"},"objectives":[
                        {"id":"o1","type":"stillwatchingcore:%s","item":"minecraft:%s","count":%d,"label":"%s"}],
                        "rewards":[],"layout":{"x":0,"y":0,"size":1}}
                        """.formatted(type, item, count, brokenLabel);
                var quest = QuestDefinitionParser.parseQuest(json, entry.getKey());
                assertEquals(target, ObjectiveText.describe(quest.objectives().get(0)));
            }
        }
    }
}

