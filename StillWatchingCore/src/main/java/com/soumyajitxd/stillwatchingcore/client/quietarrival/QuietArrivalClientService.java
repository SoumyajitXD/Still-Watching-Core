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
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.contents.LiteralContents;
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
    private static final ModEnvironment ENVIRONMENT = ModEnvironment.live();
    private static final VoiceSetupReminderGate VOICE_SETUP = new VoiceSetupReminderGate();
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
        for (String id : List.of("man", "voicechat", "securitycraft", "anomaly_rephased")) {
            if (list.isLoaded(id)) {
                loaded.add(id);
            }
        }
        FILTER.setInstalledTargetMods(loaded);
    }

    public static void onWorldJoin() {
        refreshInstalledMods();
        FILTER.onSessionStart(System.nanoTime() / 1_000_000L);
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

    public static boolean shouldOfferFirstRunNotice() {
        return StillWatchingConfig.isQuietArrivalActive(ENVIRONMENT)
                && StillWatchingConfig.showVisualEffectsAdvisory
                && ENVIRONMENT.isModLoaded("anomaly_rephased")
                && !VisualEffectsNoticeState.isNoticeDelivered();
    }

    public static boolean shouldSuppressServerSystemChat(@Nullable Component message) {
        return evaluate(QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT, message);
    }

    public static boolean shouldSuppressLocalSystemMessage(@Nullable Component message) {
        if (message != null && StillWatchingConfig.suppressRepeatedOnboardingHints
                && isVoiceSetupReminder(message) && Minecraft.getInstance().hasSingleplayerServer()
                && ENVIRONMENT.isModLoaded("voicechat") && StillWatchingConfig.isQuietArrivalActive(ENVIRONMENT)) {
            return VOICE_SETUP.suppressRepeatedReminder();
        }
        return evaluate(QuietArrivalFilter.MessageOrigin.LOCAL_CLIENT_SYSTEM, message);
    }

    private static boolean evaluate(QuietArrivalFilter.MessageOrigin origin, @Nullable Component message) {
        long now = System.nanoTime() / 1_000_000L;
        if (message == null || !FILTER.inWindow(now, StillWatchingConfig.startupAnnouncementWindowSeconds)
                || !StillWatchingConfig.isQuietArrivalActive(ENVIRONMENT)
                || (origin == QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT
                        && !Minecraft.getInstance().hasSingleplayerServer())) {
            return false;
        }
        QuietArrivalFilter.MessageInput input = toMessageInput(origin, message);
        QuietArrivalFilter.ConfigSnapshot cfg = new QuietArrivalFilter.ConfigSnapshot(
                StillWatchingConfig.quietArrivalEnabled,
                StillWatchingConfig.suppressPromotionalMessages,
                StillWatchingConfig.suppressRepeatedOnboardingHints,
                StillWatchingConfig.startupAnnouncementWindowSeconds,
                origin == QuietArrivalFilter.MessageOrigin.SERVER_SYSTEM_CHAT
                        && StillWatchingConfig.showVisualEffectsAdvisory
                        && VisualEffectsNoticeState.isNoticeDelivered()
        );
        QuietArrivalFilter.FilterDecision decision = FILTER.evaluate(input, cfg, now);
        if (decision.suppress() && StillWatchingConfig.diagnosticLogging) {
            StillWatchingCore.LOGGER.info("[QuietArrival] Suppressed {} via {} (total={})",
                    decision.category(), decision.ruleId(), FILTER.diagnostics().totalSuppressed());
        }
        return decision.suppress();
    }

    /** Keep the first genuine onboarding instruction visible in each client session. */
    static final class VoiceSetupReminderGate {
        private boolean seen;

        synchronized boolean suppressRepeatedReminder() {
            boolean repeated = seen;
            seen = true;
            return repeated;
        }
    }

    // Voice Chat 2.6.22 wraps its translated setup message with a literal mod name.
    // Match the component tree so a translated line embedded in other content passes through.
    static boolean isVoiceSetupReminder(Component message) {
        List<Component> parts = message.getSiblings();
        if (message.getContents() != ComponentContents.EMPTY
                || parts.size() != 3 || message.getStyle().getClickEvent() != null) {
            return false;
        }
        Component prefix = parts.get(0);
        Component spacer = parts.get(1);
        Component reminder = parts.get(2);
        if (!(prefix.getContents() instanceof TranslatableContents brackets)
                || !brackets.getKey().equals("chat.square_brackets") || brackets.getArgs().length != 1
                || !(brackets.getArgs()[0] instanceof Component label)
                || !isBareLiteral(label, "Simple Voice Chat") || !isBareLiteral(spacer, " ")
                || !(reminder.getContents() instanceof TranslatableContents setup)
                || !setup.getKey().equals("message.voicechat.set_up") || setup.getArgs().length != 1
                || !(setup.getArgs()[0] instanceof Component binding)) {
            return false;
        }
        return List.of(prefix, reminder, binding).stream().allMatch(part ->
                part.getSiblings().isEmpty() && part.getStyle().getClickEvent() == null);
    }

    private static boolean isBareLiteral(Component component, String text) {
        return component.getContents() instanceof LiteralContents literal && literal.text().equals(text)
                && component.getSiblings().isEmpty() && component.getStyle().getClickEvent() == null;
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
