// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.compat.quietarrival;

import com.soumyajitxd.stillwatchingcore.client.quietarrival.QuietArrivalClientService;
import com.soumyajitxd.stillwatchingcore.compat.quietarrival.QuietArrivalFilter.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class LockdownTest {
    final QuietArrivalFilter filter = new QuietArrivalFilter();
    final ConfigSnapshot cfg = new ConfigSnapshot(true,true,true,30,false);
    final long join = 900_000;

    LockdownTest() {
        filter.setInstalledTargetMods(List.of("securitycraft","voicechat","anomaly_rephased"));
        filter.onSessionStart(join);
    }

    MessageInput local(Component c) {
        return QuietArrivalClientService.toMessageInput(MessageOrigin.LOCAL_CLIENT_SYSTEM,c);
    }

    @Test void nestedStyledLocalTips() {
        for (String suffix : List.of("scHelp","discord","patreon","scserver","outdated","alarm")) {
            var input = local(Component.literal("[SecurityCraft] ").append(Component.translatable(
                    "messages.securitycraft:thanks","1.10.2.1",Component.translatable("messages.securitycraft:tip"),
                    Component.translatable("messages.securitycraft:tip." + suffix).withStyle(ChatFormatting.BLUE))));
            assertEquals(!List.of("outdated","alarm").contains(suffix), filter.evaluate(input,cfg,join).suppress());
            for (var origin : List.of(MessageOrigin.PLAYER_CHAT,MessageOrigin.SERVER_SYSTEM_CHAT))
                assertFalse(filter.evaluate(new MessageInput(origin,input.plainText(),input.translationKeys(),List.of()),cfg,join).suppress());
        }
    }

    @Test void genericLocalChatFilterRetainsVoiceSetupAndMicrophoneMessages() {
        var setup = local(Component.translatable("message.voicechat.set_up",Component.translatable("key.keyboard.v")));
        var mic = local(Component.translatable("message.voicechat.microphone_unavailable"));
        for (var input : List.of(setup,mic)) {
            assertFalse(filter.evaluate(input,cfg,join).suppress());
            assertFalse(filter.evaluate(input,cfg,join+500).suppress());
            assertFalse(filter.evaluate(input,cfg,join+30001).suppress());
        }
        assertFalse(filter.evaluate(new MessageInput(MessageOrigin.LOCAL_CLIENT_SYSTEM,"Changed binding",
                setup.translationKeys(),List.of()),cfg,join+500).suppress());
        filter.onSessionEnd();
        assertFalse(filter.evaluate(mic,cfg,join+510).suppress());
        filter.onSessionStart(join+100000);
        assertFalse(filter.evaluate(mic,cfg,join+100000).suppress());
        filter.setInstalledTargetMods(List.of());
        assertFalse(filter.evaluate(mic,cfg,join+100001).suppress());
    }

    @Test void retainSafetyAndGameplay() {
        for (String text : List.of("§e⚠WARNING⚠","Quest complete","SecurityCraft alarm","/sc help","Press V to set up")) {
            for (int i=0;i<2;i++)
                assertFalse(filter.evaluate(new MessageInput(MessageOrigin.SERVER_SYSTEM_CHAT,text,List.of(),List.of()),cfg,join+i).suppress());
        }
    }
}
