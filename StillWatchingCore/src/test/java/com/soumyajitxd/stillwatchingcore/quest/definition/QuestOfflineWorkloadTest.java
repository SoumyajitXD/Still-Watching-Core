package com.soumyajitxd.stillwatchingcore.quest.definition;

import com.google.gson.JsonParser;
import com.soumyajitxd.stillwatchingcore.client.render.QuestGraphMath;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A small repeatable offline workload, not an FPS or TPS benchmark. */
class QuestOfflineWorkloadTest {
    @Test
    void measureRegistryAndLookupWork() throws Exception {
        Path root = Path.of("src/main/resources/data/stillwatchingcore/quests");
        List<ChapterDefinition> chapters = new ArrayList<>();
        try (Stream<Path> files = Files.list(root.resolve("chapters"))) {
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                chapters.add(QuestDefinitionParser.parseChapter(Files.readString(path), path.toString()));
            }
        }
        List<String> current;
        try (Stream<Path> files = Files.walk(root.resolve("definitions"))) {
            current = new ArrayList<>();
            for (Path path : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                current.add(Files.readString(path));
            }
        }
        List<String> baseline = new ArrayList<>();
        JsonParser.parseString(Files.readString(Path.of("quest-inventory-dev3-before.json")))
                .getAsJsonArray().forEach(element -> baseline.add(element.toString()));
        assertEquals(100, baseline.size());
        assertEquals(128, current.size());
        run("baseline-100", chapters, baseline);
        run("current-128", chapters, current);
    }

    private static void run(String name, List<ChapterDefinition> chapters, List<String> json) {
        long[] samples = new long[20];
        long observed = 0;
        for (int iteration = -5; iteration < samples.length; iteration++) {
            long start = System.nanoTime();
            List<QuestDefinition> quests = new ArrayList<>();
            for (String entry : json) quests.add(QuestDefinitionParser.parseQuest(entry, name));
            QuestRegistrySnapshot snapshot = new QuestRegistrySnapshot(1, chapters, quests, List.of());
            for (QuestDefinition quest : snapshot.quests()) {
                observed += snapshot.directDependents(quest.id()).size();
                observed += QuestProgressionEngine.hasUnclaimedRewards(quest, null) ? 1 : 0;
                observed += Math.round(QuestGraphMath.worldToScreenX(quest.layout().x(), 400, 0, 1));
            }
            if (iteration >= 0) samples[iteration] = System.nanoTime() - start;
        }
        Arrays.sort(samples);
        System.out.printf("%s n=20 median=%.3f ms p95=%.3f ms checksum=%d%n", name,
                samples[10] / 1_000_000.0, samples[18] / 1_000_000.0, observed);
    }
}
