/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.quietarrival;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.compat.ModEnvironment;
import com.soumyajitxd.stillwatchingcore.compat.quietarrival.QuietArrivalFilter;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Client-side adapter bridging Minecraft components and lifecycle events to {@link QuietArrivalFilter}.
 */
public final class QuietArrivalClientService {
    private static final QuietArrivalFilter FILTER = new QuietArrivalFilter();
    private static volatile boolean pendingFirstRunNotice = false;

    private QuietArrivalClientService() {}

    public static QuietArrivalFilter filter() {
        return FILTER;
    }

    public static void refreshInstalledMods() {
        ModList list = ModList.get();
        if (list == null) {
            return;
        }
        Set<String> loaded = new HashSet<>();
        for (String id : List.of("man", "securitycraft", "voicechat", "anomaly_rephased")) {
            if (list.isLoaded(id)) {
                loaded.add(id);
            }
        }
        FILTER.setInstalledTargetMods(loaded);
    }

    public static void onWorldJoin() {
        refreshInstalledMods();
        FILTER.onSessionStart(System.currentTimeMillis());
        pendingFirstRunNotice = shouldOfferFirstRunNotice();
    }

    public static void onWorldLeave() {
        FILTER.onSessionEnd();
        pendingFirstRunNotice = false;
    }

    public static boolean consumePendingFirstRunNotice(Minecraft mc) {
        if (!pendingFirstRunNotice || mc == null || mc.player == null || mc.screen != null) {
            return false;
        }
        if (!shouldOfferFirstRunNotice()) {
            pendingFirstRunNotice = false;
            return false;
        }
        pendingFirstRunNotice = false;
        return true;
    }

    private static boolean shouldOfferFirstRunNotice() {
        ModEnvironment env = ModEnvironment.live();
        return StillWatchingConfig.isQuietArrivalActive(env)
                && StillWatchingConfig.showVisualEffectsAdvisory
                && env.isModLoaded("anomaly_rephased")
                && !VisualEffectsNoticeState.isNoticeDelivered();
    }

    public static boolean shouldSuppressServerSystemChat(@Nullable Component message) {
        return evaluate(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT, message);
    }

    public static boolean shouldSuppressLocalSystemMessage(@Nullable Component message) {
        return evaluate(QuietArrivalFilter.MessageOrigin.LOCAL_CLIENT_SYSTEM, message);
    }

    private static boolean evaluate(QuietArrivalFilter.MessageOrigin origin, @Nullable Component message) {
        if (message == null || !StillWatchingConfig.isQuietArrivalActive(ModEnvironment.live())) {
            return false;
        }
        QuietArrivalFilter.MessageInput input = toMessageInput(origin, message);
        QuietArrivalFilter.ConfigSnapshot cfg = new QuietArrivalFilter.ConfigSnapshot(
                StillWatchingConfig.quietArrivalEnabled,
                StillWatchingConfig.suppressPromotionalMessages,
                StillWatchingConfig.suppressRepeatedOnboardingHints,
                StillWatchingConfig.startupAnnouncementWindowSeconds,
                VisualEffectsNoticeState.isNoticeDelivered()
        );
        QuietArrivalFilter.FilterDecision decision = FILTER.evaluate(input, cfg, System.currentTimeMillis());
        if (decision.suppress() && StillWatchingConfig.diagnosticLogging) {
            StillWatchingCore.LOGGER.info("[QuietArrival] Suppressed {} via {} (total={})",
                    decision.category(), decision.ruleId(), FILTER.diagnostics().totalSuppressed());
        }
        return decision.suppress();
    }

    public static QuietArrivalFilter.MessageInput toMessageInput(
            QuietArrivalFilter.MessageOrigin origin,
            Component component
    ) {
        List<String> keys = new ArrayList<>();
        List<String> urls = new ArrayList<>();
        collectMetadata(component, keys, urls);
        return new QuietArrivalFilter.MessageInput(origin, component.getString(), keys, urls);
    }

    private static void collectMetadata(Component component, List<String> keys, List<String> urls) {
        if (component.getContents() instanceof TranslatableContents tc) {
            keys.add(tc.getKey());
            for (Object arg : tc.getArgs()) {
                if (arg instanceof Component childComp) {
                    collectMetadata(childComp, keys, urls);
                }
            }
        }
        Style style = component.getStyle();
        if (style != null && style.getClickEvent() != null
                && style.getClickEvent().getAction() == ClickEvent.Action.OPEN_URL) {
            urls.add(style.getClickEvent().getValue());
        }
        for (Component sibling : component.getSiblings()) {
            collectMetadata(sibling, keys, urls);
        }
    }
}
