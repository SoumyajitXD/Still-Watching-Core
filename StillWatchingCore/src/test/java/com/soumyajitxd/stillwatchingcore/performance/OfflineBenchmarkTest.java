/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.performance;

import com.soumyajitxd.stillwatchingcore.client.notification.QuestNotificationQueue;
import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.diagnostics.RollingLatencyBuffer;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncDefinitionsPacket;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinitionParser;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestNbtCodec;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Controlled offline microbenchmark suite for Still Watching Core V1.1.0-dev.2.
 * Note: Offline JVM timings measure Still Watching Core's own data structures and dispatch paths.
 * They do not directly translate to in-game Minecraft FPS.
 */
class OfflineBenchmarkTest {

    private static QuestRegistrySnapshot loadCampaignSnapshot() throws Exception {
        Path chaptersDir = Path.of("src/main/resources/data/stillwatchingcore/quests/chapters");
        Path defsDir = Path.of("src/main/resources/data/stillwatchingcore/quests/definitions");
        var chapters = Files.walk(chaptersDir).filter(p -> p.toString().endsWith(".json")).sorted()
                .map(p -> {
                    try {
                        return QuestDefinitionParser.parseChapter(Files.readString(p), p.toString());
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                })
                .toList();
        var quests = Files.walk(defsDir).filter(p -> p.toString().endsWith(".json")).sorted()
                .map(p -> {
                    try {
                        return QuestDefinitionParser.parseQuest(Files.readString(p), p.toString());
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                })
                .toList();
        return new QuestRegistrySnapshot(1, chapters, quests, List.of());
    }

    private static void reportStats(String label, double[] trialMs) {
        double sum = 0.0;
        for (double v : trialMs) sum += v;
        double mean = sum / trialMs.length;
        double sq = 0.0;
        for (double v : trialMs) sq += (v - mean) * (v - mean);
        double std = Math.sqrt(sq / trialMs.length);
        System.out.printf("[OfflineBenchmark] %-48s mean=%.3f ms  std=%.3f ms  (n=%d)%n", label, mean, std, trialMs.length);
    }

    @Test
    void benchmarkCoreDataStructuresAndDiagnostics() {
        RollingLatencyBuffer buf = new RollingLatencyBuffer(600, 50_000_000L);
        for (int i = 0; i < 10_000; i++) buf.record(100_000L + (i & 1023));

        double[] bufTrials = new double[5];
        long sink = 0;
        for (int t = 0; t < 5; t++) {
            long t0 = System.nanoTime();
            for (int i = 0; i < 100_000; i++) buf.record(100_000L + (i & 1023));
            bufTrials[t] = (System.nanoTime() - t0) / 1_000_000.0;
            sink += buf.snapshot().totalSamples();
        }
        reportStats("RollingLatencyBuffer 100k records", bufTrials);

        BoundedLookupCache<String, Boolean> cache = new BoundedLookupCache<>(256);
        String[] keys = new String[32];
        for (int i = 0; i < keys.length; i++) keys[i] = "modid:entity_" + i;
        for (int i = 0; i < 5_000; i++) cache.getOrCompute(keys[i & 31], k -> k.endsWith("0"));

        double[] cacheTrials = new double[5];
        for (int t = 0; t < 5; t++) {
            long c0 = System.nanoTime();
            for (int i = 0; i < 100_000; i++) {
                if (cache.getOrCompute(keys[i & 31], k -> k.endsWith("0"))) sink++;
            }
            cacheTrials[t] = (System.nanoTime() - c0) / 1_000_000.0;
        }
        reportStats("BoundedLookupCache 100k hits", cacheTrials);

        // Diagnostics enabled vs disabled overhead
        OverwatchDiagnostics.setActive(false);
        double[] diagOff = new double[5];
        for (int t = 0; t < 5; t++) {
            long d0 = System.nanoTime();
            for (int i = 0; i < 100_000; i++) OverwatchDiagnostics.recordQuestEval(1_000L);
            diagOff[t] = (System.nanoTime() - d0) / 1_000_000.0;
        }
        OverwatchDiagnostics.setActive(true);
        double[] diagOn = new double[5];
        for (int t = 0; t < 5; t++) {
            long d0 = System.nanoTime();
            for (int i = 0; i < 100_000; i++) OverwatchDiagnostics.recordQuestEval(1_000L);
            diagOn[t] = (System.nanoTime() - d0) / 1_000_000.0;
        }
        OverwatchDiagnostics.setActive(false);
        OverwatchDiagnostics.reset();
        reportStats("OverwatchDiagnostics.recordQuestEval 100k (OFF)", diagOff);
        reportStats("OverwatchDiagnostics.recordQuestEval 100k (ON)", diagOn);

        assertTrue(sink > 0);
    }

    @Test
    void benchmarkCampaignDispatchInventorySerializationCodecAndNotifications() throws Exception {
        QuestRegistrySnapshot snapshot = loadCampaignSnapshot();
        long sink = 0;

        // 1. Full-scan vs indexed survive lookup
        int iterations = 10_000;
        for (int w = 0; w < 2_000; w++) {
            for (var ref : snapshot.objectivesOfType(QuestObjectiveType.SURVIVE)) {
                if (ref.objective() != null) sink++;
            }
        }
        double[] fullTrials = new double[5];
        double[] idxTrials = new double[5];
        for (int t = 0; t < 5; t++) {
            long t0 = System.nanoTime();
            for (int i = 0; i < iterations; i++) {
                for (var q : snapshot.quests()) {
                    for (var obj : q.objectives()) {
                        if (QuestObjectiveType.SURVIVE.equals(obj.type())) sink++;
                    }
                }
            }
            fullTrials[t] = (System.nanoTime() - t0) / 1_000_000.0;

            long t1 = System.nanoTime();
            for (int i = 0; i < iterations; i++) {
                for (var ref : snapshot.objectivesOfType(QuestObjectiveType.SURVIVE)) {
                    if (ref.objective() != null) sink++;
                }
            }
            idxTrials[t] = (System.nanoTime() - t1) / 1_000_000.0;
        }
        reportStats("10k Full-scan SURVIVE lookup (128 quests)", fullTrials);
        reportStats("10k Indexed SURVIVE lookup (128 quests)", idxTrials);

        // 2. Inventory evaluation: dev.1 linear scan vs dev.2 O(1) itemCount map across 60 active objectives
        var invRefs = snapshot.objectivesOfType(QuestObjectiveType.INVENTORY_COUNT);
        int activeCount = Math.min(60, invRefs.size());
        ResourceLocation[] fakeInvKeys = new ResourceLocation[32];
        int[] fakeInvCounts = new int[32];
        for (int i = 0; i < 32; i++) {
            fakeInvKeys[i] = new ResourceLocation("minecraft", i % 2 == 0 ? "oak_log" : "cobblestone");
            fakeInvCounts[i] = 16;
        }

        double[] dev1InvTrials = new double[5];
        double[] dev2InvTrials = new double[5];
        for (int t = 0; t < 5; t++) {
            long t0 = System.nanoTime();
            for (int iter = 0; iter < 5_000; iter++) {
                for (int o = 0; o < activeCount; o++) {
                    ResourceLocation target = invRefs.get(o).objective().item();
                    long total = 0;
                    for (int s = 0; s < 32; s++) {
                        if (fakeInvKeys[s].equals(target)) total += fakeInvCounts[s];
                    }
                    sink += total;
                }
            }
            dev1InvTrials[t] = (System.nanoTime() - t0) / 1_000_000.0;

            long t1 = System.nanoTime();
            for (int iter = 0; iter < 5_000; iter++) {
                Map<ResourceLocation, Long> counts = new HashMap<>(24);
                for (int s = 0; s < 32; s++) {
                    counts.merge(fakeInvKeys[s], (long) fakeInvCounts[s], Long::sum);
                }
                for (int o = 0; o < activeCount; o++) {
                    ResourceLocation target = invRefs.get(o).objective().item();
                    if (target != null) sink += counts.getOrDefault(target, 0L);
                }
            }
            dev2InvTrials[t] = (System.nanoTime() - t1) / 1_000_000.0;
        }
        reportStats("5k Inventory eval dev.1-style (60 obj x 32 slots)", dev1InvTrials);
        reportStats("5k Inventory eval dev.2-style O(1) map (60 obj)", dev2InvTrials);

        // 3. Dependency propagation
        double[] depTrials = new double[5];
        for (int t = 0; t < 5; t++) {
            long t0 = System.nanoTime();
            for (int iter = 0; iter < 500; iter++) {
                PlayerQuestData pData = new PlayerQuestData(UUID.randomUUID());
                for (QuestDefinition q : snapshot.quests()) {
                    if (!q.objectives().isEmpty()) {
                        var obj = q.objectives().get(0);
                        QuestProgressionEngine.setObjectiveProgress(
                                snapshot, pData, q.id(), obj.id(), obj.target(), (qq, oo) -> oo.target()
                        );
                    }
                }
                sink += pData.getRecordsView().size();
            }
            depTrials[t] = (System.nanoTime() - t0) / 1_000_000.0;
        }
        reportStats("500x Full-campaign dependency propagation", depTrials);

        // 4. NBT Serialization round-trip
        PlayerQuestData sampleData = new PlayerQuestData(UUID.randomUUID());
        for (QuestDefinition q : snapshot.quests()) {
            sampleData.getOrCreateRecord(q.id()).markCompleted(1_700_000_000_000L);
        }
        Map<UUID, PlayerQuestData> players = Map.of(sampleData.getPlayerId(), sampleData);
        double[] nbtTrials = new double[5];
        for (int t = 0; t < 5; t++) {
            long t0 = System.nanoTime();
            for (int iter = 0; iter < 500; iter++) {
                CompoundTag tag = QuestNbtCodec.saveAll(players);
                var loaded = QuestNbtCodec.loadAll(tag);
                sink += loaded.players().size();
            }
            nbtTrials[t] = (System.nanoTime() - t0) / 1_000_000.0;
        }
        reportStats("500x QuestNbtCodec save+load (256 quests)", nbtTrials);

        // 5. Packet codec encode+decode (256 quests)
        S2CSyncDefinitionsPacket pkt = S2CSyncDefinitionsPacket.fromSnapshot(snapshot, false);
        double[] pktTrials = new double[5];
        int encodedBytes = 0;
        for (int t = 0; t < 5; t++) {
            long t0 = System.nanoTime();
            for (int iter = 0; iter < 200; iter++) {
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(32768));
                S2CSyncDefinitionsPacket.encode(pkt, buf);
                if (t == 0 && iter == 0) encodedBytes = buf.readableBytes();
                S2CSyncDefinitionsPacket decoded = S2CSyncDefinitionsPacket.decode(buf);
                sink += decoded.quests().size();
                buf.release();
            }
            pktTrials[t] = (System.nanoTime() - t0) / 1_000_000.0;
        }
        reportStats("200x S2CSyncDefinitionsPacket encode+decode (256q)", pktTrials);
        System.out.printf("[OfflineBenchmark] S2CSyncDefinitionsPacket payload (256 quests) = %d bytes%n", encodedBytes);

        // 6. Notification queue operations
        QuestNotificationQueue.clear();
        double[] notifTrials = new double[5];
        for (int t = 0; t < 5; t++) {
            long t0 = System.nanoTime();
            for (int iter = 0; iter < 10_000; iter++) {
                QuestNotificationQueue.push(new QuestNotificationQueue.Entry(
                        QuestNotificationQueue.Kind.QUEST_COMPLETED,
                        "quest_" + (iter & 127), "Quest Completed", "Quest " + iter, "Ch1",
                        "minecraft:book", false, 4000L
                ));
                if (iter % 128 == 0) {
                    var cur = QuestNotificationQueue.currentEntry();
                    if (cur != null) sink++;
                    QuestNotificationQueue.clear();
                }
            }
            notifTrials[t] = (System.nanoTime() - t0) / 1_000_000.0;
        }
        QuestNotificationQueue.clear();
        reportStats("10k QuestNotificationQueue push+drain", notifTrials);

        assertEquals(256, snapshot.quests().size());
        assertTrue(sink > 0);
    }

    @Test
    void benchmarkScaling128vs256vs512vs1024AndArchiveCache() throws Exception {
        QuestRegistrySnapshot actual256 = loadCampaignSnapshot();
        List<QuestDefinition> base256 = actual256.quests();
        QuestRegistrySnapshot snap128 = new QuestRegistrySnapshot(1, actual256.chapters(), base256.subList(0, 128), List.of());

        // Synthetic 512 and 1024 snapshots
        List<QuestDefinition> syn512 = buildSyntheticQuests(actual256, 512);
        List<QuestDefinition> syn1024 = buildSyntheticQuests(actual256, 1024);
        QuestRegistrySnapshot snap512 = new QuestRegistrySnapshot(2, actual256.chapters(), syn512, List.of());
        QuestRegistrySnapshot snap1024 = new QuestRegistrySnapshot(3, actual256.chapters(), syn1024, List.of());

        long sink = 0;
        ResourceLocation sampleCraftItem = new ResourceLocation("minecraft", "torch");
        ResourceLocation sampleKillEntity = new ResourceLocation("minecraft", "zombie");
        com.soumyajitxd.stillwatchingcore.client.render.ArchiveGraphCache archiveCache =
                new com.soumyajitxd.stillwatchingcore.client.render.ArchiveGraphCache();

        for (QuestRegistrySnapshot snap : List.of(snap128, actual256, snap512, snap1024)) {
            int count = snap.quests().size();
            // Warmup
            for (int w = 0; w < 2_000; w++) {
                sink += snap.objectivesForCraftItem(sampleCraftItem).size();
                sink += snap.objectivesForKillEntity(sampleKillEntity).size();
            }

            double[] unindexedTrials = new double[5];
            double[] indexedTrials = new double[5];
            for (int t = 0; t < 5; t++) {
                long u0 = System.nanoTime();
                for (int i = 0; i < 10_000; i++) {
                    for (var ref : snap.objectivesOfType(QuestObjectiveType.CRAFT_ITEM)) {
                        if (sampleCraftItem.equals(ref.objective().item())) sink++;
                    }
                    for (var ref : snap.objectivesOfType(QuestObjectiveType.KILL_ENTITY)) {
                        if (sampleKillEntity.equals(ref.objective().entity())) sink++;
                    }
                }
                unindexedTrials[t] = (System.nanoTime() - u0) / 1_000_000.0;

                long k0 = System.nanoTime();
                for (int i = 0; i < 10_000; i++) {
                    sink += snap.objectivesForCraftItem(sampleCraftItem).size();
                    sink += snap.objectivesForKillEntity(sampleKillEntity).size();
                }
                indexedTrials[t] = (System.nanoTime() - k0) / 1_000_000.0;
            }
            reportStats("10k Unindexed Craft+Kill scan (" + count + "q)", unindexedTrials);
            reportStats("10k Indexed Craft+Kill lookup (" + count + "q)", indexedTrials);

            double[] searchTrials = new double[5];
            for (int t = 0; t < 5; t++) {
                long s0 = System.nanoTime();
                for (int i = 0; i < 1_000; i++) {
                    sink += archiveCache.search(snap, "nether", 8).size();
                }
                searchTrials[t] = (System.nanoTime() - s0) / 1_000_000.0;
            }
            reportStats("1k ArchiveGraphCache.search (" + count + "q)", searchTrials);
        }
        assertTrue(sink > 0);
    }

    private static List<QuestDefinition> buildSyntheticQuests(QuestRegistrySnapshot base, int targetCount) {
        List<QuestDefinition> result = new java.util.ArrayList<>(targetCount);
        List<QuestDefinition> src = base.quests();
        for (int i = 0; i < targetCount; i++) {
            QuestDefinition template = src.get(i % src.size());
            if (i < src.size()) {
                result.add(template);
            } else {
                ResourceLocation newId = new ResourceLocation(template.id().getNamespace(),
                        template.id().getPath() + "_syn_" + i);
                result.add(new QuestDefinition(
                        newId, template.chapterId(), template.title() + " #" + i,
                        template.subtitle(), template.description(), template.icon(),
                        List.of(), template.dependencyMode(), template.objectives(),
                        template.rewards(), template.layout(), true, false, false, null
                ));
            }
        }
        return result;
    }
}
