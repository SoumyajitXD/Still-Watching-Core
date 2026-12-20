// Copyright 2026 SoumyajitXD
// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.quest.reward;

import com.soumyajitxd.stillwatchingcore.performance.*;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestNbtCodec;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.soumyajitxd.stillwatchingcore.quest.reward.RewardClaimResult.*;

class DeliveryPathTest {
    @BeforeAll static void bootstrap() { RegistryFixture.init(); }
    private final com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot snapshot =
            QualificationFixture.snapshot(7);
    private final net.minecraft.resources.ResourceLocation id = snapshot.quests().get(0).id();

    class Recipient implements QuestRewardService.Delivery {
        PlayerQuestData data = new PlayerQuestData(UUID.randomUUID());
        Inventory inv = new Inventory(null);
        int dirty, points, levels;
        boolean cancel;
        public Inventory inventory() { return inv; }
        public boolean xp(int amount, boolean level) {
            return QuestRewardService.grantXp(amount, () -> level ? levels : points, n -> {
                if (!cancel) {
                    if (level) levels += n;
                    else points += n;
                }
            });
        }
        public void dirty() { dirty++; }
        void reload() {
            var uuid = data.getPlayerId();
            data = QuestNbtCodec.loadAll(QuestNbtCodec.saveAll(Map.of(uuid,data))).players().get(uuid);
        }
        RewardClaimResult claim(String selector) {
            return QuestRewardService.process(this,data,snapshot,selector==null,selector==null?null:id,selector).status();
        }
        void complete() { data.getOrCreateRecord(id).markCompleted(1); }
        void fill() { for (int i=0;i<36;i++) inv.setItem(i,new ItemStack(Items.STONE,64)); }
    }

    @Test void rejectedSelectorsAndMissingAuthority() {
        var r = new Recipient();
        assertEquals(INVALID_REQUEST,QuestRewardService.claimAllAvailable(null,snapshot).status());
        for (var key : List.of("p","i","l")) {
            assertEquals(INVALID_REQUEST,QuestRewardService.claimReward(null,snapshot,id,key).status());
            assertEquals(QUEST_NOT_COMPLETED,r.claim(key));
            assertEquals(QUEST_NOT_COMPLETED,QuestRewardService.process(r,r.data,snapshot,false,
                    snapshot.quests().get(1).id(),key).status());
        }
        r.complete();
        assertEquals(QUEST_NOT_FOUND,QuestRewardService.process(r,r.data,
                com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot.EMPTY,false,id,"").status());
        assertEquals(REWARD_NOT_FOUND,r.claim(" "));
        assertEquals(REWARD_NOT_FOUND,r.claim("stale"));
        assertEquals(0,r.dirty+r.points+r.levels);
        assertTrue(r.inv.isEmpty());
    }

    @Test void constrainedClaimAllReloadAndExactCapacity() {
        var r = new Recipient();
        r.complete();
        r.data.getOrCreateRecord(snapshot.quests().get(2).id()).markCompleted(2);
        r.fill();
        assertEquals(PARTIAL_SUCCESS,r.claim(null));
        assertEquals(12,r.points);
        assertEquals(1,r.dirty);
        r.reload();
        assertEquals(Set.of("p"),r.data.getRecord(id).getClaimedRewardIdsView());
        assertEquals(INSUFFICIENT_INVENTORY_SPACE,r.claim(null));
        r.inv.getItem(0).shrink(4);
        assertEquals(PARTIAL_SUCCESS,r.claim(null));
        assertEquals(64,r.inv.getItem(0).getCount());
        assertEquals(24,r.points);
        assertEquals(2,r.levels);
        r.inv.getItem(1).shrink(4);
        assertEquals(SUCCESS,r.claim(null));
        r.reload();
        assertEquals(ALREADY_CLAIMED,r.claim(null));
        assertEquals(6,r.dirty);
        assertEquals(4,r.levels);
    }

    @Test void orderedRequestsAndIndependentPlayers() {
        var a = new Recipient();
        var b = new Recipient();
        a.complete();
        b.complete();
        for (String key : List.of("i","l","p")) {
            assertEquals(SUCCESS,a.claim(key));
            assertEquals(ALREADY_CLAIMED,a.claim(key));
        }
        a.reload();
        assertEquals(ALREADY_CLAIMED,a.claim(""));
        assertEquals(4,a.inv.getItem(0).getCount());
        assertEquals(0,b.dirty);
        assertEquals(SUCCESS,b.claim(""));
        assertEquals(12,b.points);
        assertEquals(3,b.dirty);
    }

    @Test void dev4PartialGrantResumes() throws Exception {
        // SNBT emitted by 02d16d5 QuestNbtCodec.savePlayer for the same fixture.
        var legacy = net.minecraft.nbt.TagParser.parseTag("""
                {quests:{"stillwatchingcore:a":{claimed_rewards:["p"],completed:1b,completed_at:1700000000000L,objectives:{}}}}
                """);
        var r = new Recipient();
        r.data = QuestNbtCodec.loadPlayer(new UUID(0,4),legacy);
        assertEquals(SUCCESS,r.claim(""));
        assertEquals(0,r.points);
        assertEquals(2,r.levels);
        assertEquals(4,r.inv.getItem(0).getCount());
        r.reload();
        assertEquals(ALREADY_CLAIMED,r.claim(""));
    }

    @Test void overflowingXpDoesNotInvokeGrant() {
        assertFalse(QuestRewardService.grantXp(12,()->Integer.MAX_VALUE-1,n->fail()));
    }

    @Test void canceledXpStaysPending() {
        var r = new Recipient();
        r.complete();
        r.cancel = true;
        for (String key : List.of("p","l")) assertEquals(INVALID_REQUEST,r.claim(key));
        assertEquals(0,r.dirty);
        r.cancel = false;
        assertEquals(SUCCESS,r.claim(""));
        assertEquals(3,r.dirty);
    }

    @Test void unexpectedRemainderAndExceptionRestoreAllSlots() {
        for (boolean fail : List.of(false,true)) {
            var r = new Recipient();
            r.complete();
            r.inv = new Inventory(null) {
                @Override public boolean add(ItemStack stack) {
                    setItem(40,stack.split(1));
                    setItem(0,stack.split(1));
                    if (fail) throw new IllegalStateException();
                    return true;
                }
            };
            r.inv.setItem(40,new ItemStack(Items.APPLE));
            if (fail) assertThrows(IllegalStateException.class,() -> r.claim("i"));
            else assertEquals(INSUFFICIENT_INVENTORY_SPACE,r.claim("i"));
            assertTrue(r.inv.getItem(0).isEmpty());
            assertTrue(r.inv.getItem(40).is(Items.APPLE));
            assertEquals(0,r.dirty);
            assertFalse(r.data.getRecord(id).isRewardClaimed("i"));
        }
    }

    // Standalone Dev.5 delivery cost. Keep player/setup allocation out of the timed region.
    public static void main(String[] args) {
        bootstrap();
        var suite = new DeliveryPathTest();
        var meter = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long thread = Thread.currentThread().getId();
        for (int iteration=-25;iteration<40;iteration++) {
            for (String key : List.of("i","p","l","")) {
                var recipients = new ArrayList<Recipient>();
                for (int i=0;i<200;i++) {
                    var r = suite.new Recipient();
                    r.complete();
                    recipients.add(r);
                }
                long before = meter.getThreadAllocatedBytes(thread);
                long start = System.nanoTime();
                for (var r : recipients) {
                    if (r.claim(key)!=SUCCESS) throw new AssertionError();
                }
                long elapsed = System.nanoTime()-start;
                long bytes = meter.getThreadAllocatedBytes(thread)-before;
                for (var r : recipients) {
                    if (r.dirty != (key.isEmpty()?3:1) || r.claim(key)!=ALREADY_CLAIMED) throw new AssertionError();
                }
                if (iteration>=0) System.out.println("GRANT,"+iteration+","+(key.isEmpty()?"bundle":key)+","+elapsed+","+bytes);
            }
        }
    }
}
