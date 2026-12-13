/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.mixin;

import com.soumyajitxd.stillwatchingcore.client.quietarrival.QuietArrivalClientService;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Client-only hook for local mod chat reminders routed through {@link LocalPlayer#sendSystemMessage(Component)},
 * which bypass Forge's {@code ClientChatReceivedEvent.System}.
 */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerChatMixin {
    @Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"), cancellable = true)
    private void stillwatchingcore$filterLocalSystemMessage(Component message, CallbackInfo ci) {
        if (QuietArrivalClientService.shouldSuppressLocalSystemMessage(message)) {
            ci.cancel();
        }
    }
}
