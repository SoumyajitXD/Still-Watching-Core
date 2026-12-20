// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.client;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CProgressDeltaPacket;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RevisionTest {
    @Test void mismatchedTrackingIsIgnored() {
        ClientQuestCache.reset();
        try {
            var id = new ResourceLocation("stillwatchingcore:timber_protocol");
            int revision = ClientQuestCache.getSnapshot().revision();
            ClientPacketHandler.INSTANCE.onProgressDelta(new S2CProgressDeltaPacket(revision+1,
                    List.of(),List.of(),List.of(),List.of(),List.of(),true,id));
            assertNull(ClientQuestCache.getPlayerData().getTrackedQuestId());
        } finally { ClientQuestCache.reset(); }
    }
}
