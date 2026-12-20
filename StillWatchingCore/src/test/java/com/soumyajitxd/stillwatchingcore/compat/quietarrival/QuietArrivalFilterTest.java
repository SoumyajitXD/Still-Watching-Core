/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat.quietarrival;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QuietArrivalFilterTest {
    private static QuietArrivalFilter.ConfigSnapshot enabledConfig(boolean visualDelivered) {
        return new QuietArrivalFilter.ConfigSnapshot(true, true, true, 30, visualDelivered);
    }

    private static QuietArrivalFilter newActiveFilter(long joinedAtMs, String... mods) {
        QuietArrivalFilter filter = new QuietArrivalFilter();
        filter.setInstalledTargetMods(List.of(mods));
        filter.onSessionStart(joinedAtMs);
        return filter;
    }

    @Test
    void suppressesKnownPromotionsAndAcknowledgedAdvisoryInWindow() {
        QuietArrivalFilter filter = newActiveFilter(1000L, "man", "securitycraft", "voicechat", "anomaly_rephased");
        var cfg = enabledConfig(true);

        var man = filter.evaluate(new QuietArrivalFilter.MessageInput(
                QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                "Join our Kofi and get early access to new updates!",
                List.of(),
                List.of("https://ko-fi.com/mproductions")
        ), cfg, 2500L);
        assertTrue(man.suppress());
        assertEquals(QuietArrivalFilter.SuppressionCategory.PROMOTIONAL, man.category());

        var sc = filter.evaluate(new QuietArrivalFilter.MessageInput(
                QuietArrivalFilter.MessageOrigin.LOCAL_CLIENT_SYSTEM,
                "[SecurityCraft] Thanks for using SecurityCraft v1.10.2.1! Tip: The official SecurityCraft Minecraft server is back! Join using this IP: securitycraft.nodecraft.gg",
                List.of("messages.securitycraft:thanks", "messages.securitycraft:tip.scserver"),
                List.of()
        ), cfg, 2600L);
        assertTrue(sc.suppress());
        assertEquals(QuietArrivalFilter.SuppressionCategory.PROMOTIONAL, sc.category());

        var vc = filter.evaluate(new QuietArrivalFilter.MessageInput(
                QuietArrivalFilter.MessageOrigin.LOCAL_CLIENT_SYSTEM,
                "[Simple Voice Chat] Press V to set up",
                List.of("message.voicechat.set_up"),
                List.of()
        ), cfg, 2700L);
        assertFalse(vc.suppress());

        for (String line : List.of(
                "\u00a7e\u26a0WARNING\u26a0",
                "\u00a76This mod contains effects that may be harmful to people with sensitive vision. If that's the case, find this file and open it:",
                "(Your minecraft folder)\\config\\anomaly_client.toml",
                "\u00a76In the [Effects] category, set: anxiety = false, and restart the game."
        )) {
            var anomaly = filter.evaluate(new QuietArrivalFilter.MessageInput(
                    QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT, line, List.of(), List.of()
            ), cfg, 2800L);
            assertTrue(anomaly.suppress(), "Expected suppression for line: " + line);
            assertEquals(QuietArrivalFilter.SuppressionCategory.VISUAL_EFFECTS_WARNING, anomaly.category());
        }
        assertEquals(6, filter.diagnostics().totalSuppressed());
    }

    @Test
    void preservesAnomalyWarningUntilReplacementNoticeDelivered() {
        QuietArrivalFilter filter = newActiveFilter(1000L, "anomaly_rephased");
        var cfgUndelivered = enabledConfig(false);

        var res = filter.evaluate(new QuietArrivalFilter.MessageInput(
                QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                "\u00a7e\u26a0WARNING\u26a0",
                List.of(),
                List.of()
        ), cfgUndelivered, 1500L);
        assertFalse(res.suppress());
    }

    @Test
    void preservesNearMatchesUnknownMessagesAndImportantCommunication() {
        QuietArrivalFilter filter = newActiveFilter(1000L, "man", "securitycraft", "voicechat", "anomaly_rephased");
        var cfg = enabledConfig(true);

        List<QuietArrivalFilter.MessageInput> mustPass = List.of(
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                        "[SecurityCraft] Bound camera at (12, 64, -8) to monitor.",
                        List.of("messages.securitycraft:cameraMonitor.bound"), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.LOCAL_CLIENT_SYSTEM,
                        "[Simple Voice Chat] You do not have permission to speak",
                        List.of("message.voicechat.no_speak_permission"), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                        "Soumyajit7038 has made the advancement [Feeling Watched]",
                        List.of("chat.type.advancement.goal"), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                        "Soumyajit7038 fell from a high place",
                        List.of("death.attack.fall"), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                        "Thanks for using SecurityCraft! Your SecurityCraft version is outdated!",
                        List.of("messages.securitycraft:thanks", "messages.securitycraft:tip.outdated"), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                        "Thanks for using SecurityCraft! The SecurityCraft server is back! Your version is outdated!",
                        List.of("messages.securitycraft:thanks", "messages.securitycraft:tip.scserver",
                                "messages.securitycraft:tip.outdated"), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                        "?WARNING?", List.of(), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.LOCAL_CLIENT_SYSTEM,
                        "\u26a0WARNING\u26a0", List.of(), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                        "Server maintenance in 5 minutes.", List.of(), List.of()),
                new QuietArrivalFilter.MessageInput(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                        "Join our community Discord for rules!", List.of(), List.of())
        );

        for (var input : mustPass) {
            assertFalse(filter.evaluate(input, cfg, 2000L).suppress(), "Must pass: " + input.plainText());
        }
    }

    @Test
    void neverSuppressesPlayerChat() {
        QuietArrivalFilter filter = newActiveFilter(1000L, "man", "securitycraft", "voicechat", "anomaly_rephased");
        var cfg = enabledConfig(true);
        var playerMsg = new QuietArrivalFilter.MessageInput(
                QuietArrivalFilter.MessageOrigin.PLAYER_CHAT,
                "Join our Kofi and get early access to new updates!",
                List.of(),
                List.of()
        );
        assertFalse(filter.evaluate(playerMsg, cfg, 1500L).suppress());
    }

    @Test
    void respectsDisabledModeWindowExpirationAndSessionReset() {
        QuietArrivalFilter filter = newActiveFilter(1000L, "man", "voicechat");
        var input = new QuietArrivalFilter.MessageInput(
                QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                "Join our Kofi and get early access to new updates!",
                List.of(),
                List.of()
        );

        assertFalse(filter.evaluate(input, new QuietArrivalFilter.ConfigSnapshot(false, true, true, 30, true), 2000L).suppress());
        assertFalse(filter.evaluate(input, new QuietArrivalFilter.ConfigSnapshot(true, false, true, 30, true), 2000L).suppress());
        assertFalse(filter.evaluate(input, enabledConfig(true), 32_000L).suppress());

        filter.onSessionEnd();
        assertFalse(filter.isSessionActive());
        assertFalse(filter.evaluate(input, enabledConfig(true), 33_000L).suppress());

        filter.onSessionStart(50_000L);
        assertTrue(filter.isSessionActive());
        assertEquals(0, filter.diagnostics().totalSuppressed());
        assertTrue(filter.evaluate(input, enabledConfig(true), 51_000L).suppress());
    }

    @Test
    void respectsInstalledModPresence() {
        QuietArrivalFilter filter = newActiveFilter(1000L, "voicechat");
        var manMsg = new QuietArrivalFilter.MessageInput(
                QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT,
                "Join our Kofi and get early access to new updates!",
                List.of(),
                List.of()
        );
        assertFalse(filter.evaluate(manMsg, enabledConfig(true), 1500L).suppress());
    }
}
