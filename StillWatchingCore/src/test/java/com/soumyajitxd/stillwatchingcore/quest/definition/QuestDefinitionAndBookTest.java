package com.soumyajitxd.stillwatchingcore.quest.definition;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestDefinitionAndBookTest {
    private static final String VALID_CHAPTER_JSON = """
            {
              "schema_version": 1,
              "id": "stillwatchingcore:test_chapter",
              "order_index": 0,
              "title": "Test Chapter",
              "subtitle": "Subtitle",
              "icon": { "item": "minecraft:book" }
            }
            """;

    private static String minimalQuest(String id, String depsJson) {
        return """
                {
                  "schema_version": 1,
                  "id": "%s",
                  "chapter": "stillwatchingcore:test_chapter",
                  "title": "Quest %s",
                  "description": "Desc",
                  "icon": { "item": "minecraft:oak_log" },
                  "dependencies": %s,
                  "objectives": [
                    { "id": "obj1", "type": "stillwatchingcore:inventory_count", "item": "minecraft:oak_log", "count": 4 }
                  ],
                  "rewards": [
                    { "id": "rew1", "type": "stillwatchingcore:xp_points", "amount": 25 }
                  ],
                  "layout": { "x": 0.0, "y": 0.0, "size": 1.0, "style": "standard" }
                }
                """.formatted(id, id, depsJson);
    }

    @Test
    void bundledQuestBookParsesAndValidatesCleanly() throws IOException {
        Path chaptersDir = Path.of("src/main/resources/data/stillwatchingcore/quests/chapters");
        Path defsDir = Path.of("src/main/resources/data/stillwatchingcore/quests/definitions");

        List<ChapterDefinition> chapters;
        try (Stream<Path> s = Files.walk(chaptersDir)) {
            chapters = s.filter(p -> p.toString().endsWith(".json"))
                    .sorted()
                    .map(p -> {
                        try {
                            return QuestDefinitionParser.parseChapter(Files.readString(p), p.toString());
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .toList();
        }

        List<QuestDefinition> quests;
        try (Stream<Path> s = Files.walk(defsDir)) {
            quests = s.filter(p -> p.toString().endsWith(".json"))
                    .sorted()
                    .map(p -> {
                        try {
                            return QuestDefinitionParser.parseQuest(Files.readString(p), p.toString());
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .toList();
        }

        assertEquals(4, chapters.size(), "Expected exactly 4 chapters");
        assertEquals(128, quests.size(), "Expected exactly 128 unique quests");

        var result = QuestDefinitionValidator.validate(chapters, quests, QuestDefinitionValidator.RegistryLookup.PERMISSIVE);
        assertTrue(result.isValid(), () -> "Validation errors: " + result.errors());
        assertEquals(0, result.warnings().size(), () -> "Unexpected layout/validation warnings: " + result.warnings());

        QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(1, chapters, quests, result.warnings());
        assertEquals(32, snapshot.questsInChapter(new ResourceLocation("stillwatchingcore", "first_night_no_excuses")).size());
        assertEquals(32, snapshot.questsInChapter(new ResourceLocation("stillwatchingcore", "overworld_control_room")).size());
        assertEquals(32, snapshot.questsInChapter(new ResourceLocation("stillwatchingcore", "nether_logistics_department")).size());
        assertEquals(32, snapshot.questsInChapter(new ResourceLocation("stillwatchingcore", "endgame_receipts")).size());
        for (QuestDefinition quest : snapshot.quests()) {
            for (ResourceLocation depId : quest.dependencies()) {
                QuestDefinition dep = snapshot.getQuest(depId);
                if (dep == null || !dep.chapterId().equals(quest.chapterId())) continue;
                for (QuestDefinition other : snapshot.questsInChapter(quest.chapterId())) {
                    if (other.id().equals(dep.id()) || other.id().equals(quest.id())) continue;
                    double ax = dep.layout().x(), ay = dep.layout().y();
                    double dx = quest.layout().x() - ax, dy = quest.layout().y() - ay;
                    double lengthSquared = dx * dx + dy * dy;
                    double t = lengthSquared == 0 ? 0 : Math.max(0, Math.min(1,
                            ((other.layout().x() - ax) * dx + (other.layout().y() - ay) * dy) / lengthSquared));
                    double distance = Math.hypot(other.layout().x() - (ax + t * dx),
                            other.layout().y() - (ay + t * dy));
                    double radius = 12.0 * other.layout().size() / 28.0;
                    assertTrue(distance >= radius, () -> "Edge " + dep.id() + " -> " + quest.id()
                            + " passes through " + other.id());
                }
            }
        }
    }

    @Test
    void rejectsUnsupportedSchemaVersionAndUnknownFields() {
        String badSchema = VALID_CHAPTER_JSON.replace("\"schema_version\": 1", "\"schema_version\": 99");
        assertThrows(IllegalArgumentException.class, () -> QuestDefinitionParser.parseChapter(badSchema, "bad_schema"));

        String unknownField = VALID_CHAPTER_JSON.replace("\"subtitle\": \"Subtitle\",", "\"subtitle\": \"Subtitle\", \"bogus\": 123,");
        assertThrows(IllegalArgumentException.class, () -> QuestDefinitionParser.parseChapter(unknownField, "unknown_field"));
    }

    @Test
    void detectsDuplicateIdsMissingRefsAndDependencyCycles() {
        ChapterDefinition ch = QuestDefinitionParser.parseChapter(VALID_CHAPTER_JSON, "ch");
        QuestDefinition q1 = QuestDefinitionParser.parseQuest(minimalQuest("stillwatchingcore:a", "[\"stillwatchingcore:b\"]"), "a");
        QuestDefinition q2 = QuestDefinitionParser.parseQuest(minimalQuest("stillwatchingcore:b", "[\"stillwatchingcore:a\"]"), "b");

        var cycleRes = QuestDefinitionValidator.validate(List.of(ch), List.of(q1, q2), QuestDefinitionValidator.RegistryLookup.PERMISSIVE);
        assertFalse(cycleRes.isValid());
        assertTrue(cycleRes.errors().stream().anyMatch(e -> e.contains("Circular")));

        QuestDefinition missingDep = QuestDefinitionParser.parseQuest(minimalQuest("stillwatchingcore:c", "[\"stillwatchingcore:missing\"]"), "c");
        var missingRes = QuestDefinitionValidator.validate(List.of(ch), List.of(missingDep), QuestDefinitionValidator.RegistryLookup.PERMISSIVE);
        assertFalse(missingRes.isValid());
        assertTrue(missingRes.errors().stream().anyMatch(e -> e.contains("missing dependency")));

        var dupRes = QuestDefinitionValidator.validate(List.of(ch), List.of(q1, q1), QuestDefinitionValidator.RegistryLookup.PERMISSIVE);
        assertFalse(dupRes.isValid());
        assertTrue(dupRes.errors().stream().anyMatch(e -> e.contains("Duplicate quest ID")));
    }
}
