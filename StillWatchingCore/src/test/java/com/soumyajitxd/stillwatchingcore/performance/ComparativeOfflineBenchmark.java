
/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.performance;

import com.soumyajitxd.stillwatchingcore.client.render.ArchiveGraphCache;
import com.soumyajitxd.stillwatchingcore.network.PacketCodecBounds;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CProgressDeltaPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncDefinitionsPacket;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinitionParser;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestNbtCodec;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.ProgressDelta;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.LongSupplier;

/** Forked offline workloads. Does not start a client, a server, or Minecraft world simulation. */
public final class ComparativeOfflineBenchmark {
    private record Work(String name, int size, int players, int repetitions, LongSupplier action) {}

    private static final ResourceLocation CHAPTER = new ResourceLocation("stillwatchingcore", "fixture");
    private static final String TARGET = "minecraft:torch";
    private static final String[] ITEMS = {TARGET, "minecraft:stick", "minecraft:stone", "minecraft:sand",
            "minecraft:apple", "minecraft:bread", "minecraft:dirt", "minecraft:iron_ingot"};
    private static final int WARMUP = 14;
    private static final int SAMPLES = 24;
    private static final int MAX_SCALING_CHAIN = 16;
    private static volatile long consumed;
    private static volatile ProgressDelta observed;

    private ComparativeOfflineBenchmark() {}

    public static void main(String[] args) throws Exception {
        if (Runtime.version().feature() != 17) throw new IllegalStateException("Benchmark JVM must be Java 17");
        int fork = Integer.parseInt(args[0]);
        System.out.printf("BENCH_JVM,%d,%s,%s,%s%n", fork, Runtime.version(), System.getProperty("java.vendor"),
                ManagementFactory.getRuntimeMXBean().getInputArguments());
        var allocation = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        if (!allocation.isThreadAllocatedMemorySupported()) throw new IllegalStateException("Allocation counter unavailable");
        allocation.setThreadAllocatedMemoryEnabled(true);
        int thread = Math.toIntExact(Thread.currentThread().getId());
        List<Work> all = new ArrayList<>();
        for (int size : new int[]{256}) {
            all.addAll(workloads(size));
        }
        boolean isolate = args.length == 2 && args[1].equals("tailsOnly");
        boolean tail = isolate || (args.length == 2 && args[1].equals("tail"));
        addCampaignWork(all, tail);
        if (isolate) all.removeIf(w -> w.players()!=64 ||
                !List.of("mixed","persistence_roundtrip","split").contains(w.name()));
        var cpu = ManagementFactory.getThreadMXBean();
        var heap = ManagementFactory.getMemoryMXBean();
        var compiler = ManagementFactory.getCompilationMXBean();
        if (args.length == 2 && args[1].equals("focused")) {
            all.removeIf(work -> !List.of("idle_inventory", "cached_fingerprint", "cold_fingerprint").contains(work.name()));
            all.replaceAll(work -> new Work(work.name(),256,1,work.repetitions()*20,work.action()));
            addFocusedWork(all);
        }
        Collections.shuffle(all, new Random(19271L + fork));

        for (int iteration = isolate ? -30 : -WARMUP; iteration < (isolate ? 80 : tail ? 32 : SAMPLES); iteration++) {
            for (Work work : all) {
                long gc = TailLab.gc(false), ms = TailLab.gc(true);
                long used = heap.getHeapMemoryUsage().getUsed();
                long jit = compiler.getTotalCompilationTime();
                long cpuStart = cpu.getCurrentThreadCpuTime();
                long startAlloc = allocation.getThreadAllocatedBytes(thread);
                long started = System.nanoTime();
                long result = 0L;
                for (int repetition = 0; repetition < work.repetitions(); repetition++) {
                    result += work.action().getAsLong();
                }
                long elapsed = System.nanoTime() - started;
                long bytes = allocation.getThreadAllocatedBytes(thread) - startAlloc;
                long cpuNs = cpu.getCurrentThreadCpuTime()-cpuStart;
                consumed = consumed * 31 + result;
                if (tail && iteration >= 0) {
                    System.out.println("META,"+(TailLab.gc(false)-gc)+","+(TailLab.gc(true)-ms)+","+used+","
                            +heap.getHeapMemoryUsage().getUsed()+","+cpuNs+","+(compiler.getTotalCompilationTime()-jit));
                }
                if (result == 0) throw new AssertionError("Unused or empty workload: " + work.name());
                if (iteration >= 0) {
                    System.out.printf(Locale.ROOT, "BENCH_SAMPLE,%d,%d,%s,%d,%d,%d,%d,%d,%d%n",
                            fork, iteration, work.name(), work.size(), work.players(), work.repetitions(),
                            elapsed, bytes, result);
                }
            }
            Collections.rotate(all, 7);
        }
        System.out.println("BENCH_SINK," + consumed);
    }

    private static QuestRegistrySnapshot fixture(int size) {
        var chapter = QuestDefinitionParser.parseChapter("""
                {"schema_version":1,"id":"stillwatchingcore:fixture","title":"Fixture","order_index":0,
                "icon":{"item":"minecraft:torch"}}
                """, "fixture");
        List<QuestDefinition> quests = new ArrayList<>(size);
        for (int index = 0; index < size; index++) {
            String parent = index % MAX_SCALING_CHAIN == 0 ? "" : "\"stillwatchingcore:fixture_" + (index - 1) + "\"";
            String kind = index % 2 == 0 ? "craft_item" : "inventory_count";
            String item = ITEMS[(index + index / ITEMS.length) % ITEMS.length];
            quests.add(QuestDefinitionParser.parseQuest("""
                    {"schema_version":1,"id":"stillwatchingcore:fixture_%d","chapter":"stillwatchingcore:fixture",
                    "title":"Fixture quest %d","description":"Synthetic benchmark fixture %d",
                    "icon":{"item":"minecraft:torch"},"dependencies":[%s],"objectives":[
                    {"id":"obj","type":"stillwatchingcore:%s","item":"%s","count":3}],
                    "rewards":[{"id":"r1","type":"stillwatchingcore:xp_points","amount":12}],
                    "layout":{"x":%d,"y":%d,"size":1}}
                    """.formatted(index, index, index, parent, kind, item, index % MAX_SCALING_CHAIN,
                    index / MAX_SCALING_CHAIN), "fixture " + index));
        }
        return new QuestRegistrySnapshot(1, List.of(chapter), quests, List.of());
    }

    private static void addFocusedWork(List<Work> work) {
        int[] slots = new int[41];
        boolean[] matching = new boolean[41];
        java.util.Arrays.fill(slots, 1);
        matching[40] = true;
        work.add(new Work("timber_slots",256,1,10000,() -> {
            slots[40] = slots[40] == 15 ? 16 : 15;
            return com.soumyajitxd.stillwatchingcore.quest.detector.DetectorRules
                    .qualifyingItems(slots,matching,16);
        }));
        var campaign = fixture(256);
        var original = campaign.quests().get(0);
        var key = new ResourceLocation("minecraft:end/kill_dragon");
        var chapter = QuestDefinitionParser.parseChapter("""
                {"schema_version":1,"id":"stillwatchingcore:fixture","title":"Fixture","order_index":0,
                 "icon":{"item":"minecraft:torch"}}
                """, "fixture");
        var quests = new ArrayList<>(campaign.quests());
        quests.set(quests.indexOf(original), QuestDefinitionParser.parseQuest("""
                {"schema_version":1,"id":"%s","chapter":"stillwatchingcore:fixture",
                 "title":"Advancement","description":"Advancement probe","icon":{"item":"minecraft:torch"},
                 "dependencies":[],"objectives":[{"id":"obj","type":"stillwatchingcore:advancement",
                 "advancement":"minecraft:end/kill_dragon","count":1}],
                 "rewards":[{"id":"r1","type":"stillwatchingcore:xp_points","amount":12}],
                 "layout":{"x":0,"y":0,"size":1}}
                """.formatted(original.id()),"advancement probe"));
        var snapshot = new QuestRegistrySnapshot(1,List.of(chapter),quests,List.of());
        work.add(new Work("advancement_hit",256,1,1000,() -> {
            var data = new PlayerQuestData(new UUID(1,2));
            var delta = new ProgressDelta();
            for (var ref : snapshot.objectivesForAdvancement(key)) {
                QuestProgressionEngine.setObjectiveProgress(snapshot,data,ref.quest().id(),
                        ref.objective().id(),1,null,delta);
            }
            return delta.getNewlyCompletedQuests().size();
        }));
    }

    private static void addCampaignWork(List<Work> work, boolean tail) throws Exception {
        var chapters = new ArrayList<com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition>();
        var quests = new ArrayList<QuestDefinition>();
        try (var paths = Files.walk(Path.of("src/main/resources/data/stillwatchingcore/quests"))) {
            for (Path path : paths.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                if (path.getParent().endsWith("chapters"))
                    chapters.add(QuestDefinitionParser.parseChapter(Files.readString(path), path.toString()));
                else quests.add(QuestDefinitionParser.parseQuest(Files.readString(path), path.toString()));
            }
        }
        var snapshot = new QuestRegistrySnapshot(1, chapters, quests, List.of());
        if (tail) {
            work.add(new Work("native_inventory",256,1,100,TailLab.inventory(snapshot)));
            for (int n : new int[]{1,4,16,64}) {
                for (String mode : TailLab.modes) {
                    work.add(new Work(mode,256,n,1,TailLab.population(quests,n,mode)));
                }
            }
        }
        var packet = S2CSyncDefinitionsPacket.fromSnapshot(snapshot, false);
        var root = quests.get(0);
        var id = new UUID(0, 1);
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            S2CSyncDefinitionsPacket.encode(packet, buffer);
            System.out.println("BENCH_SIZE,campaign,256," + buffer.readableBytes());
            buffer.clear();
            com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncPlayerProgressPacket.encode(
                    com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncPlayerProgressPacket.fromCampaign(
                            snapshot, new PlayerQuestData(id)), buffer);
            System.out.println("BENCH_SIZE,fresh_player,256," + buffer.readableBytes());
            buffer.clear();
            S2CProgressDeltaPacket.encode(new S2CProgressDeltaPacket(1,List.of(),List.of(),List.of(),
                    List.of(),List.of(),true,root.id()),buffer);
            System.out.println("BENCH_SIZE,track,256," + buffer.readableBytes());
            buffer.clear();
            var claim = new com.soumyajitxd.stillwatchingcore.quest.reward.QuestRewardService.ClaimedReward(
                    root.id(),root.rewards().get(0).id());
            S2CProgressDeltaPacket.encode(S2CProgressDeltaPacket.fromClaimBatches(1,List.of(claim)).get(0),buffer);
            System.out.println("BENCH_SIZE,claim_delta,256," + buffer.readableBytes());
        } finally { buffer.release(); }
        work.add(new Work("campaign_encode",256,1,3,() -> {
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                S2CSyncDefinitionsPacket.encode(packet,buf);
                return buf.readableBytes();
            } finally { buf.release(); }
        }));
        work.add(new Work("claim_record_save",256,1,100,() -> {
            var data = new PlayerQuestData(id);
            var record = data.getOrCreateRecord(root.id());
            record.markCompleted(123);
            record.markRewardClaimed(root.rewards().get(0).id());
            return QuestNbtCodec.saveAll(Map.of(id,data)).size();
        }));
        work.add(new Work("snapshot_indexes",256,1,2,() ->
                new QuestRegistrySnapshot(1,chapters,quests,List.of()).quests().size()));
        work.add(new Work("cold_fingerprint",256,1,1,() -> {
            com.soumyajitxd.stillwatchingcore.quest.persistence.QuestMigrationService.clearFingerprintCache();
            return com.soumyajitxd.stillwatchingcore.quest.persistence.QuestMigrationService
                    .computeSnapshotFingerprints(snapshot).size();
        }));
        work.add(new Work("cached_fingerprint",256,1,1000,() -> {
            return com.soumyajitxd.stillwatchingcore.quest.persistence.QuestMigrationService
                    .computeSnapshotFingerprints(snapshot).size();
        }));
    }

    private static List<Work> workloads(int size) {
        QuestRegistrySnapshot snapshot = fixture(size);
        ResourceLocation target = new ResourceLocation(TARGET);
        List<QuestDefinition> quests = snapshot.quests();
        QuestDefinition root = snapshot.getQuest(new ResourceLocation("stillwatchingcore", "fixture_0"));
        var cache = new ArchiveGraphCache();
        var player = new PlayerQuestData(new UUID(0, 1));
        var definitionPacket = S2CSyncDefinitionsPacket.fromSnapshot(snapshot, false);
        var delta = new ProgressDelta();
        for (int i = 0; i < 1; i++) delta.recordObjectiveUpdate(quests.get(i).id(), "obj", 1);
        var increment = S2CProgressDeltaPacket.fromDelta(snapshot.revision(), delta);
        if (size <= PacketCodecBounds.MAX_QUESTS) {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                S2CSyncDefinitionsPacket.encode(definitionPacket, buffer);
                System.out.printf("BENCH_SIZE,definitions,%d,%d%n", size, buffer.readableBytes());
                buffer.clear();
                S2CProgressDeltaPacket.encode(increment, buffer);
                System.out.printf("BENCH_SIZE,progress,%d,%d%n", size, buffer.readableBytes());
            } finally {
                buffer.release();
            }
        }

        List<Work> work = new ArrayList<>();
        var filter = new com.soumyajitxd.stillwatchingcore.compat.quietarrival.QuietArrivalFilter();
        filter.onSessionStart(0);
        var cfg = new com.soumyajitxd.stillwatchingcore.compat.quietarrival.QuietArrivalFilter.ConfigSnapshot(true,true,true,30,false);
        var msg = new com.soumyajitxd.stillwatchingcore.compat.quietarrival.QuietArrivalFilter.MessageInput(
                com.soumyajitxd.stillwatchingcore.compat.quietarrival.QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                "Ordinary server announcement", List.of(), List.of());
        work.add(new Work("chat_pass", size, 1, 1000, () -> filter.evaluate(msg,cfg,123).suppress() ? 0 : 1));
        work.add(new Work("idle_inventory",size,1,1000,
                com.soumyajitxd.stillwatchingcore.event.ScheduleLab.idle()));
        var missing = new ResourceLocation("minecraft:absent");
        System.out.println("BENCH_CANDIDATES," + snapshot.objectivesForCraftItem(missing).size() + "," + snapshot.objectivesForCraftItem(target).size());
        work.add(new Work("miss",size,1,1200,() -> 1 + snapshot.objectivesForCraftItem(missing).size()));
        work.add(new Work("advancement_miss",size,1,1200,() -> 1 + snapshot.objectivesForAdvancement(missing).size()));
        work.add(new Work("registry_build",size,1,1,() -> fixture(size).quests().size()));
        work.add(new Work("unchanged_objective",size,1,1000,() ->
                (observed = QuestProgressionEngine.setObjectiveProgress(snapshot,player,root.id(),"obj",0,null)).isDirty() ? 0 : 1));
        work.add(new Work("partial_progress",size,1,500,() ->
                (observed = QuestProgressionEngine.setObjectiveProgress(snapshot,new PlayerQuestData(new UUID(0,1)),root.id(),"obj",1,null))
                        .getObjectiveUpdates().size()));
        work.add(new Work("unindexed_dispatch", size, 1, 1200, () -> {
            long matches = 0;
            for (var candidate : snapshot.objectivesOfType(QuestObjectiveType.CRAFT_ITEM)) {
                if (target.equals(candidate.objective().item())) matches++;
            }
            return matches;
        }));
        work.add(new Work("indexed_dispatch", size, 1, 1200, () -> snapshot.objectivesForCraftItem(target).size()));
        work.add(new Work("archive_search", size, 1, 120, () -> cache.search(snapshot, "fixture quest 12", 8).size()));
        work.add(new Work("archive_rebuild", size, 1, 8, () -> {
            var cold = new ArchiveGraphCache();
            cold.ensureFilteredGraph(snapshot, CHAPTER, ArchiveGraphCache.FilterMode.ALL, 0, player);
            return cold.filteredNodes().size() + cold.filteredEdges().size();
        }));
        work.add(new Work("archive_cached_draw_list", size, 1, 200, () -> {
            cache.ensureFilteredGraph(snapshot, CHAPTER, ArchiveGraphCache.FilterMode.ALL, 0, player);
            return cache.filteredNodes().size() + cache.filteredEdges().size();
        }));
        if (size <= PacketCodecBounds.MAX_QUESTS) {
            work.add(new Work("definitions_codec", size, 1, 4, () -> {
                FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
                try {
                    S2CSyncDefinitionsPacket.encode(definitionPacket, buffer);
                    return S2CSyncDefinitionsPacket.decode(buffer).quests().size();
                } finally {
                    buffer.release();
                }
            }));
        }
        work.add(new Work("progress_delta_codec", size, 1, 150, () -> {
            FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                S2CProgressDeltaPacket.encode(increment, buffer);
                return S2CProgressDeltaPacket.decode(buffer).objectiveUpdates().size();
            } finally {
                buffer.release();
            }
        }));
        for (int players : new int[]{1, 4, 16, 64}) {
            Map<UUID, PlayerQuestData> completed = completedPlayers(quests, players);
            work.add(new Work("persistence_roundtrip", size, players, 1, () ->
                    QuestNbtCodec.loadAll(QuestNbtCodec.saveAll(completed)).players().size()));
            work.add(new Work("completion_and_dependencies", size, players, 10, () -> {
                long result = 0;
                for (UUID id : completed.keySet()) {
                    var fresh = new PlayerQuestData(id);
                    var changes = QuestProgressionEngine.setObjectiveProgress(snapshot, fresh, root.id(), "obj", 3,
                            (quest, objective) -> objective.target());
                    result += changes.getNewlyCompletedQuests().size() + changes.getNewlyUnlockedQuests().size();
                }
                return result;
            }));
            work.add(new Work("individual_reward_eligibility", size, players, 250, () -> {
                long eligible = 0;
                for (PlayerQuestData data : completed.values()) {
                    if (QuestProgressionEngine.hasUnclaimedRewards(root, data.getRecord(root.id()))) eligible++;
                }
                return eligible;
            }));
            work.add(new Work("claim_all_eligibility", size, players, 40, () -> {
                long eligible = 0;
                for (PlayerQuestData data : completed.values()) {
                    for (QuestDefinition quest : quests) {
                        if (QuestProgressionEngine.hasUnclaimedRewards(quest, data.getRecord(quest.id()))) eligible++;
                    }
                }
                return eligible;
            }));
        }
        return work;
    }

    private static Map<UUID, PlayerQuestData> completedPlayers(List<QuestDefinition> quests, int players) {
        Map<UUID, PlayerQuestData> result = new LinkedHashMap<>();
        for (int index = 0; index < players; index++) {
            UUID id = new UUID(0, index);
            var data = new PlayerQuestData(id);
            for (QuestDefinition quest : quests) data.getOrCreateRecord(quest.id()).markCompleted(1_700_000_000_000L);
            result.put(id, data);
        }
        return result;
    }
}

