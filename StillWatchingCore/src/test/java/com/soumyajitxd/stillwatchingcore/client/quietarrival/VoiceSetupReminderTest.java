// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.client.quietarrival;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoiceSetupReminderTest {
    @Test
    void preservesFirstSetupInstructionAndSuppressesOnlyRepeats() {
        var gate = new QuietArrivalClientService.VoiceSetupReminderGate();
        assertFalse(gate.suppressRepeatedReminder());
        assertTrue(gate.suppressRepeatedReminder());
        assertTrue(gate.suppressRepeatedReminder());
        assertFalse(new QuietArrivalClientService.VoiceSetupReminderGate().suppressRepeatedReminder());
    }

    @Test
    void acceptsInstalledProducerShapeAcrossKeyBindings() {
        for (String key : new String[]{"key.keyboard.v", "key.mouse.middle", "key.keyboard.unknown"}) {
            assertTrue(QuietArrivalClientService.isVoiceSetupReminder(
                    wrap(Component.translatable("message.voicechat.set_up",
                            Component.translatable(key).withStyle(ChatFormatting.BOLD, ChatFormatting.UNDERLINE)))));
        }
    }

    @Test
    void leavesSetupLookalikesAndVoiceDiagnosticsVisible() {
        var setup = Component.translatable("message.voicechat.set_up", Component.literal("V"));
        assertFalse(QuietArrivalClientService.isVoiceSetupReminder(setup));
        assertFalse(QuietArrivalClientService.isVoiceSetupReminder(wrap(setup).append("Quest complete")));
        assertFalse(QuietArrivalClientService.isVoiceSetupReminder(wrap(Component.literal("Press V to set up"))));
        assertFalse(QuietArrivalClientService.isVoiceSetupReminder(
                wrap(Component.translatable("message.voicechat.microphone_unavailable"))));
        assertFalse(QuietArrivalClientService.isVoiceSetupReminder(wrap(setup.copy().withStyle(style ->
                style.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/help"))))));
    }

    private static MutableComponent wrap(Component content) {
        return Component.empty()
                .append(ComponentUtils.wrapInSquareBrackets(Component.literal("Simple Voice Chat"))
                        .withStyle(ChatFormatting.GREEN))
                .append(" ")
                .append(content);
    }
}
