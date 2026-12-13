/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network;

import com.soumyajitxd.stillwatchingcore.network.packet.S2CProgressDeltaPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CRewardClaimResultPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncDefinitionsPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.S2CSyncPlayerProgressPacket;

/**
 * Side-safe callback interface implemented only on the client distribution.
 */
public interface ClientPacketSink {
    void onSyncDefinitions(S2CSyncDefinitionsPacket packet);

    void onSyncPlayerProgress(S2CSyncPlayerProgressPacket packet);

    void onProgressDelta(S2CProgressDeltaPacket packet);

    void onRewardClaimResult(S2CRewardClaimResultPacket packet);
}
