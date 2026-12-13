package com.soumyajitxd.stillwatchingcore.network;

import com.soumyajitxd.stillwatchingcore.network.packet.C2SClaimRewardPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SRequestSnapshotPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SSetTrackedQuestPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CProgressDeltaPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CRewardClaimResultPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncPlayerProgressPacket;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardClaimResult;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkProtocolTest {
    @Test
    void packetsRoundTripAndEnforceBounds() {
        ResourceLocation qId = new ResourceLocation("stillwatchingcore", "timber_protocol");

        FriendlyByteBuf claimBuf = new FriendlyByteBuf(Unpooled.buffer());
        C2SClaimRewardPacket.encode(new C2SClaimRewardPacket(false, qId, "reward_1"), claimBuf);
        C2SClaimRewardPacket decodedClaim = C2SClaimRewardPacket.decode(claimBuf);
        assertEquals(qId, decodedClaim.questId());
        assertEquals("reward_1", decodedClaim.rewardId());

        // Reject invalid C2SClaimRewardPacket with claimAll=false and null questId
        FriendlyByteBuf invalidClaimBuf = new FriendlyByteBuf(Unpooled.buffer());
        invalidClaimBuf.writeBoolean(false);
        invalidClaimBuf.writeBoolean(false);
        invalidClaimBuf.writeUtf("");
        assertThrows(IllegalArgumentException.class, () -> C2SClaimRewardPacket.decode(invalidClaimBuf));

        // Reject oversized collection count
        FriendlyByteBuf oversizedBuf = new FriendlyByteBuf(Unpooled.buffer());
        oversizedBuf.writeVarInt(999999);
        assertThrows(IllegalArgumentException.class, () -> PacketCodecBounds.readBoundedCount(oversizedBuf, PacketCodecBounds.MAX_QUESTS));

        // Round-trip S2CProgressDeltaPacket
        FriendlyByteBuf deltaBuf = new FriendlyByteBuf(Unpooled.buffer());
        S2CProgressDeltaPacket delta = new S2CProgressDeltaPacket(
                3,
                List.of(new S2CProgressDeltaPacket.ObjectiveUpdateEntry(qId, "collect_logs", 12L)),
                List.of(),
                List.of(qId),
                List.of(),
                List.of(new S2CProgressDeltaPacket.ClaimedRewardEntry(qId, "reward_1")),
                true,
                qId
        );
        S2CProgressDeltaPacket.encode(delta, deltaBuf);
        S2CProgressDeltaPacket decodedDelta = S2CProgressDeltaPacket.decode(deltaBuf);
        assertEquals(3, decodedDelta.definitionRevision());
        assertEquals(12L, decodedDelta.objectiveUpdates().get(0).progress());
        assertEquals(qId, decodedDelta.trackedQuestId());

        // Round-trip S2CRewardClaimResultPacket & C2SRequestSnapshotPacket & C2SSetTrackedQuestPacket & S2CSyncPlayerProgressPacket
        FriendlyByteBuf resBuf = new FriendlyByteBuf(Unpooled.buffer());
        S2CRewardClaimResultPacket.encode(new S2CRewardClaimResultPacket(RewardClaimResult.INSUFFICIENT_INVENTORY_SPACE, qId, 0), resBuf);
        assertEquals(RewardClaimResult.INSUFFICIENT_INVENTORY_SPACE, S2CRewardClaimResultPacket.decode(resBuf).status());

        FriendlyByteBuf reqBuf = new FriendlyByteBuf(Unpooled.buffer());
        C2SRequestSnapshotPacket.encode(new C2SRequestSnapshotPacket(7), reqBuf);
        assertEquals(7, C2SRequestSnapshotPacket.decode(reqBuf).clientKnownRevision());

        FriendlyByteBuf trackBuf = new FriendlyByteBuf(Unpooled.buffer());
        C2SSetTrackedQuestPacket.encode(new C2SSetTrackedQuestPacket(qId), trackBuf);
        assertEquals(qId, C2SSetTrackedQuestPacket.decode(trackBuf).questId());

        FriendlyByteBuf syncProgBuf = new FriendlyByteBuf(Unpooled.buffer());
        S2CSyncPlayerProgressPacket.encode(new S2CSyncPlayerProgressPacket(
                2, qId, List.of(new S2CSyncPlayerProgressPacket.QuestProgressEntry(qId, true, 100L, Map.of("o", 1L), Set.of("r1")))
        ), syncProgBuf);
        assertEquals(1, S2CSyncPlayerProgressPacket.decode(syncProgBuf).entries().size());
    }

    @Test
    void rateLimiterEnforcesCooldown() {
        ServerRateLimiter limiter = new ServerRateLimiter(200L);
        UUID p = UUID.randomUUID();
        assertTrue(limiter.tryAcquire(p, 1000L));
        assertFalse(limiter.tryAcquire(p, 1100L));
        assertTrue(limiter.tryAcquire(p, 1250L));
    }
}
