package com.soumyajitxd.stillwatchingcore.client.render;

import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinitionParser;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchiveGraphCacheTest {
    @Test
    void searchFilterAndDirtyInvalidationWorkAcross256Quests() throws Exception {
        Path root = Path.of("src/main/resources/data/stillwatchingcore/quests");
        List<ChapterDefinition> chapters;
        try (Stream<Path> s = Files.list(root.resolve("chapters"))) {
            chapters = s.filter(p -> p.toString().endsWith(".json")).sorted()
                    .map(p -> {
                        try { return QuestDefinitionParser.parseChapter(Files.readString(p), p.toString()); }
                        catch (Exception e) { throw new RuntimeException(e); }
                    }).toList();
        }
        List<QuestDefinition> quests;
        try (Stream<Path> s = Files.walk(root.resolve("definitions"))) {
            quests = s.filter(p -> p.toString().endsWith(".json")).sorted()
                    .map(p -> {
                        try { return QuestDefinitionParser.parseQuest(Files.readString(p), p.toString()); }
                        catch (Exception e) { throw new RuntimeException(e); }
                    }).toList();
        }

        QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(1, chapters, quests, List.of());
        ArchiveGraphCache cache = new ArchiveGraphCache();

        List<QuestDefinition> matches = cache.search(snapshot, "netherite", 8);
        assertFalse(matches.isEmpty());
        assertTrue(matches.size() <= 8);
        assertTrue(cache.search(snapshot, "", 8).isEmpty());

        ResourceLocation ch1 = new ResourceLocation("stillwatchingcore", "first_night_no_excuses");
        PlayerQuestData data = new PlayerQuestData(UUID.randomUUID());

        cache.ensureFilteredGraph(snapshot, ch1, ArchiveGraphCache.FilterMode.ALL, 1L, data);
        assertEquals(32, cache.filteredNodes().size());
        assertFalse(cache.filteredEdges().isEmpty());

        cache.ensureFilteredGraph(snapshot, ch1, ArchiveGraphCache.FilterMode.COMPLETED, 1L, data);
        assertEquals(0, cache.filteredNodes().size());

        // Complete a quest and bump progressRevision -> cache invalidates cleanly
        ResourceLocation firstWarning = new ResourceLocation("stillwatchingcore", "the_first_warning");
        QuestProgressRecord rec = data.getOrCreateRecord(firstWarning);
        rec.markCompleted(1234L);

        cache.ensureFilteredGraph(snapshot, ch1, ArchiveGraphCache.FilterMode.COMPLETED, 2L, data);
        assertEquals(1, cache.filteredNodes().size());
        assertEquals(firstWarning, cache.filteredNodes().get(0).quest().id());

        cache.ensureFilteredGraph(snapshot, ch1, ArchiveGraphCache.FilterMode.UNCLAIMED, 2L, data);
        assertEquals(1, cache.filteredNodes().size());
    }
}
