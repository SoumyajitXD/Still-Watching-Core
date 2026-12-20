// Copyright 2026 SoumyajitXD
// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.performance;

import com.soumyajitxd.stillwatchingcore.quest.definition.*;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestNbtCodec;
import com.soumyajitxd.stillwatchingcore.quest.progression.*;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.gameplay.detection.NativeObjectiveEvaluator;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import java.lang.management.*;
import java.util.*;
import java.util.function.LongSupplier;

final class TailLab {
    private static final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
    static long gc(boolean time) {
        long sum = 0;
        for (var bean : collectors) sum += time ? bean.getCollectionTime() : bean.getCollectionCount();
        return sum;
    }

    static LongSupplier population(List<QuestDefinition> quests, int players, String type) {
        var rows = new LinkedHashMap<UUID, PlayerQuestData>();
        for (int i = 0; i < players; i++) {
            var id = new UUID(0,i);
            var data = new PlayerQuestData(id);
            rows.put(id,data);
            String mode = type.equals("mixed") ? modes[(i+2)%6] : type;
            int count = switch (mode) {
                case "fresh" -> 0;
                case "partial" -> 48;
                case "late" -> 220;
                default -> 256;
            };
            for (var q : quests.subList(0,count)) {
                var r = data.getOrCreateRecord(q.id());
                boolean done = !mode.equals("dense") && !mode.equals("partial");
                if (done) r.markCompleted(1700000000000L);
                for (var obj : q.objectives()) r.setObjectiveProgress(obj.id(), done ? obj.target() : 1);
                int claims = switch (mode) {
                    case "claimed" -> q.rewards().size();
                    case "split" -> Math.max(0,q.rewards().size()-1);
                    default -> 0;
                };
                for (int k=0;k<claims;k++) r.markRewardClaimed(q.rewards().get(k).id());
            }
        }
        var nbt = QuestNbtCodec.saveAll(rows);
        if (!QuestNbtCodec.saveAll(QuestNbtCodec.loadAll(nbt).players()).equals(nbt)) throw new AssertionError(type);
        System.out.println("STATE,"+type+","+players+","+nbt.hashCode());
        return () -> QuestNbtCodec.loadAll(QuestNbtCodec.saveAll(rows)).players().size();
    }

    static final String[] modes = {"fresh","partial","late","dense","split","claimed","mixed"};

    static LongSupplier inventory(QuestRegistrySnapshot snapshot) throws Exception {
        RegistryFixture.init();
        var inv = new Inventory(null);
        Item[] items = {Items.STONE,Items.APPLE,Items.OAK_LOG,Items.TORCH,Items.IRON_INGOT,Items.DIRT};
        for (int i=0;i<36;i++) inv.setItem(i,new ItemStack(items[i%items.length],i+1));
        var refs = snapshot.objectivesOfType(QuestObjectiveType.INVENTORY_COUNT);
        var data = new PlayerQuestData(new UUID(0,1));
        for (var q : snapshot.quests()) {
            if (q.objectives().stream().noneMatch(o -> o.type().equals(QuestObjectiveType.INVENTORY_COUNT)))
                data.getOrCreateRecord(q.id()).markCompleted(1);
        }
        // Access the unchanged private Dev.4 implementation identically in both forks.
        var cls = Class.forName(NativeObjectiveEvaluator.class.getName()+"$InventoryCounts");
        var ctor = cls.getDeclaredConstructor(Inventory.class);
        var method = cls.getDeclaredMethod("count",ObjectiveDefinition.class);
        ctor.setAccessible(true);
        method.setAccessible(true);
        return () -> {
            try {
                var summary = ctor.newInstance(inv);
                var delta = new ProgressDelta();
                long[] result = {0};
                NativeObjectiveEvaluator.evaluateStateCandidates(snapshot,data,refs,(q,o) -> {
                    if (!o.type().equals(QuestObjectiveType.INVENTORY_COUNT)) return 0;
                    try {
                        long value = (long) method.invoke(summary,o);
                        result[0] += 1+value;
                        return value;
                    } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                },delta);
                return result[0];
            } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
        };
    }
}
