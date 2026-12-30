// Copyright 2026 SoumyajitXD
// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.client;

import com.soumyajitxd.stillwatchingcore.network.packet.*;
import com.soumyajitxd.stillwatchingcore.performance.QualificationFixture;
import com.soumyajitxd.stillwatchingcore.quest.progression.*;
import com.soumyajitxd.stillwatchingcore.quest.reward.*;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import java.util.*;
import java.util.function.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class SyncSequenceTest {
    private final ClientPacketHandler client = ClientPacketHandler.INSTANCE;
    @BeforeEach @AfterEach void reset() {
        ClientQuestCache.reset();
        com.soumyajitxd.stillwatchingcore.client.notification.QuestNotificationQueue.clear();
    }

    private <T> T wire(T message, BiConsumer<T,FriendlyByteBuf> encode, Function<FriendlyByteBuf,T> decode) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            encode.accept(message,buf);
            System.out.println(message.getClass().getSimpleName()+" bytes="+buf.readableBytes());
            var decoded = decode.apply(buf);
            assertEquals(0,buf.readableBytes());
            return decoded;
        } finally { buf.release(); }
    }
    void definitions(int rev) {
        client.onSyncDefinitions(wire(S2CSyncDefinitionsPacket.fromSnapshot(QualificationFixture.snapshot(rev),rev>1),
                S2CSyncDefinitionsPacket::encode,S2CSyncDefinitionsPacket::decode));
    }
    void full(int rev,PlayerQuestData data) {
        client.onSyncPlayerProgress(wire(S2CSyncPlayerProgressPacket.fromCampaign(QualificationFixture.snapshot(rev),data),
                S2CSyncPlayerProgressPacket::encode,S2CSyncPlayerProgressPacket::decode));
    }
    void delta(S2CProgressDeltaPacket packet) {
        client.onProgressDelta(wire(packet,S2CProgressDeltaPacket::encode,S2CProgressDeltaPacket::decode));
    }

    @Test void orderedReplayTrackingAndClaims() {
        var snapshot = QualificationFixture.snapshot(1);
        var id = snapshot.quests().get(0).id();
        var data = new PlayerQuestData(UUID.randomUUID());
        definitions(1);
        full(1,data);
        assertEquals(0, ClientQuestCache.countCompletedTotal());
        assertFalse(ClientQuestCache.hasAnyUnclaimedRewards());
        for (int value : new int[]{1,4,8}) {
            var change = QuestProgressionEngine.setObjectiveProgress(snapshot,data,id,"obj",value,null);
            var packet = S2CProgressDeltaPacket.fromDeltaBatches(1,change).get(0);
            delta(packet);
            long revision = ClientQuestCache.getProgressRevision();
            delta(packet);
            assertEquals(revision,ClientQuestCache.getProgressRevision());
            assertEquals(value,ClientQuestCache.getPlayerData().getRecord(id).getObjectiveProgress("obj"));
        }
        assertTrue(ClientQuestCache.getPlayerData().getRecord(id).isCompleted());
        assertEquals(1, ClientQuestCache.countCompletedTotal());
        assertEquals(1, ClientQuestCache.countCompletedInChapter(snapshot.quests().get(0).chapterId()));
        assertTrue(ClientQuestCache.hasAnyUnclaimedRewards());
        delta(new S2CProgressDeltaPacket(1,List.of(),List.of(),List.of(),List.of(),List.of(),true,id));
        assertEquals(id,ClientQuestCache.getPlayerData().getTrackedQuestId());
        var claim = S2CProgressDeltaPacket.fromClaimBatches(1,List.of(new QuestRewardService.ClaimedReward(id,"p"))).get(0);
        delta(claim);
        assertTrue(ClientQuestCache.hasAnyUnclaimedRewards());
        assertEquals(1, ClientQuestCache.countCompletedTotal());
        delta(claim);
        assertTrue(ClientQuestCache.hasAnyUnclaimedRewards());
        client.onRewardClaimResult(wire(new S2CRewardClaimResultPacket(RewardClaimResult.SUCCESS,id,1),
                S2CRewardClaimResultPacket::encode,S2CRewardClaimResultPacket::decode));
        assertTrue(ClientQuestCache.getActiveFeedback().contains("Claimed"));
        assertEquals(Set.of("p"),ClientQuestCache.getPlayerData().getRecord(id).getClaimedRewardIdsView());
        delta(S2CProgressDeltaPacket.fromClaimBatches(1, List.of(
                new QuestRewardService.ClaimedReward(id, "i"),
                new QuestRewardService.ClaimedReward(id, "l"))).get(0));
        assertFalse(ClientQuestCache.hasAnyUnclaimedRewards());
        assertEquals(1, ClientQuestCache.countCompletedTotal());
        for (int i=0;i<1000;i++) assertTrue(S2CProgressDeltaPacket.fromDeltaBatches(1,
                QuestProgressionEngine.setObjectiveProgress(snapshot,data,id,"obj",8,null)).isEmpty());
    }

    @Test void staleAndMissingMessagesRecoverOnFullSync() {
        var id = QualificationFixture.snapshot(1).quests().get(0).id();
        var a = new PlayerQuestData(UUID.randomUUID());
        a.getOrCreateRecord(id).setObjectiveProgress("obj",2);
        full(1,a);
        assertNull(ClientQuestCache.getPlayerData().getRecord(id));
        definitions(1);
        full(1,a);
        definitions(1);
        assertNotNull(ClientQuestCache.getPlayerData().getRecord(id));
        definitions(2);
        full(1,a);
        delta(new S2CProgressDeltaPacket(1,List.of(),List.of(),List.of(),List.of(),List.of(),true,id));
        assertNull(ClientQuestCache.getPlayerData().getRecord(id));
        assertNull(ClientQuestCache.getPlayerData().getTrackedQuestId());
        a.getOrCreateRecord(id).setObjectiveProgress("obj",6);
        full(2,a);
        assertEquals(6,ClientQuestCache.getPlayerData().getRecord(id).getObjectiveProgress("obj"));
        ClientQuestCache.reset();
        definitions(2);
        full(2,new PlayerQuestData(UUID.randomUUID()));
        assertNull(ClientQuestCache.getPlayerData().getRecord(id));
    }

    @Test void progressSummaryRebuildsOnFullSyncAndReset() {
        var snapshot = QualificationFixture.snapshot(1);
        var quest = snapshot.quests().get(0);
        definitions(1);
        assertEquals(0, ClientQuestCache.countCompletedTotal());
        assertEquals(0, ClientQuestCache.countCompletedInChapter(quest.chapterId()));
        assertFalse(ClientQuestCache.hasAnyUnclaimedRewards());
        var progressed = new PlayerQuestData(UUID.randomUUID());
        progressed.getOrCreateRecord(quest.id()).markCompleted(42L);
        full(1, progressed);
        assertEquals(1, ClientQuestCache.countCompletedTotal());
        assertEquals(1, ClientQuestCache.countCompletedInChapter(quest.chapterId()));
        assertTrue(ClientQuestCache.hasAnyUnclaimedRewards());
        full(1, new PlayerQuestData(UUID.randomUUID()));
        assertEquals(0, ClientQuestCache.countCompletedTotal());
        assertFalse(ClientQuestCache.hasAnyUnclaimedRewards());
        full(1, progressed);
        assertTrue(ClientQuestCache.hasAnyUnclaimedRewards());
        ClientQuestCache.reset();
        assertEquals(0, ClientQuestCache.countCompletedTotal());
        assertEquals(0, ClientQuestCache.countCompletedInChapter(quest.chapterId()));
        assertFalse(ClientQuestCache.hasAnyUnclaimedRewards());
    }

    @Test void rejectAmbiguousClaimAll() {
        var id = QualificationFixture.snapshot(1).quests().get(0).id();
        assertThrows(IllegalArgumentException.class,()->wire(new C2SClaimRewardPacket(true,id,"p"),
                C2SClaimRewardPacket::encode,C2SClaimRewardPacket::decode));
    }
}
