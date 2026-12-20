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
    @Test
    void keyedEventIndexesMatchReferenceScanAndAreSnapshotScoped() throws IOException {
        Path defs = Path.of("src/main/resources/data/stillwatchingcore/quests/definitions");
        List<QuestDefinition> quests;
        try (Stream<Path> paths = Files.walk(defs)) {
            quests = paths.filter(p -> p.toString().endsWith(".json")).sorted().map(p -> {
                try { return QuestDefinitionParser.parseQuest(Files.readString(p), p.toString()); }
                catch (IOException e) { throw new RuntimeException(e); }
            }).toList();
        }
        QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(1, List.of(), quests, List.of());
        var advancements = snapshot.objectivesOfType(com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType.ADVANCEMENT);
        var actions = snapshot.objectivesOfType(com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType.INTERACT_ACTION);
        for (var ref : advancements) {
            var key = ref.objective().advancement();
            if (key != null) assertEquals(advancements.stream().filter(x -> key.equals(x.objective().advancement())).toList(), snapshot.objectivesForAdvancement(key));
        }
        for (var ref : actions) {
            var key = ref.objective().action();
            if (key != null) assertEquals(actions.stream().filter(x -> key.equals(x.objective().action())).toList(), snapshot.objectivesForAction(key));
        }
        assertTrue(snapshot.objectivesForAction("missing-action").isEmpty());
        assertTrue(snapshot.objectivesForAdvancement(new ResourceLocation("test", "missing")).isEmpty());
        QuestRegistrySnapshot reloaded = new QuestRegistrySnapshot(2, List.of(), List.of(), List.of());
        for (var ref : actions) if (ref.objective().action() != null) assertTrue(reloaded.objectivesForAction(ref.objective().action()).isEmpty());
        for (var ref : advancements) if (ref.objective().advancement() != null) assertTrue(reloaded.objectivesForAdvancement(ref.objective().advancement()).isEmpty());
        if (!actions.isEmpty() && actions.get(0).objective().action() != null) {
            assertThrows(UnsupportedOperationException.class, () -> snapshot.objectivesForAction(actions.get(0).objective().action()).clear());
        }
    }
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

        assertEquals(8, chapters.size(), "Expected exactly eight chapters");
        assertEquals(256, quests.size(), "Expected exactly 256 unique quests");

        var result = QuestDefinitionValidator.validate(chapters, quests, QuestDefinitionValidator.RegistryLookup.PERMISSIVE);
        assertTrue(result.isValid(), () -> "Validation errors: " + result.errors());
        assertEquals(0, result.warnings().size(), () -> "Unexpected layout/validation warnings: " + result.warnings());

        QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(1, chapters, quests, result.warnings());
        List<String> order = List.of("first_night_no_excuses", "beyond_the_darkness",
                "overworld_control_room", "fortress_of_the_living", "nether_logistics_department",
                "into_the_inferno", "the_final_horizon", "endgame_receipts");
        assertEquals(order, snapshot.chapters().stream().map(chapter -> chapter.id().getPath()).toList());
        for (ChapterDefinition chapter : snapshot.chapters()) {
            assertEquals(32, snapshot.questsInChapter(chapter.id()).size(), chapter.id().toString());
        }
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

    @Test
    void extendedEventIndexesMatchReferenceScansAndAreImmutable() throws IOException {
        Path defs = Path.of("src/main/resources/data/stillwatchingcore/quests/definitions");
        List<QuestDefinition> quests;
        try (Stream<Path> paths = Files.walk(defs)) {
            quests = paths.filter(p -> p.toString().endsWith(".json")).sorted().map(p -> {
                try { return QuestDefinitionParser.parseQuest(Files.readString(p), p.toString()); }
                catch (IOException e) { throw new RuntimeException(e); }
            }).toList();
        }
        QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(1, List.of(), quests, List.of());

        var crafts = snapshot.objectivesOfType(com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType.CRAFT_ITEM);
        for (var ref : crafts) {
            var item = ref.objective().item();
            if (item != null && !ref.objective().anyItem() && ref.objective().itemTag() == null) {
                assertTrue(snapshot.objectivesForCraftItem(item).contains(ref));
            }
        }
        assertTrue(snapshot.objectivesForCraftItem(new ResourceLocation("minecraft", "nonexistent_item")).isEmpty());

        var kills = snapshot.objectivesOfType(com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType.KILL_ENTITY);
        for (var ref : kills) {
            var ent = ref.objective().entity();
            if (ent != null && !ref.objective().hostilePolicy() && ref.objective().entityTag() == null) {
                assertTrue(snapshot.objectivesForKillEntity(ent).contains(ref));
            }
        }
        assertThrows(UnsupportedOperationException.class, () -> snapshot.wildcardKillObjectives().clear());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.wildcardCraftObjectives().clear());
    }
}
