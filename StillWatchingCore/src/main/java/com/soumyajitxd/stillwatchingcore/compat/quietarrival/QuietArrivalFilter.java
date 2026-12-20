/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.compat.quietarrival;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure, deterministic startup announcement classifier and bounded session-window controller
 * for Quiet Arrival. Kept free of Minecraft/Forge client classes so all edge cases are
 * exhaustively unit-testable offline.
 */
public final class QuietArrivalFilter {
    public enum MessageOrigin {
        SERVER_SYSTEM_CHAT,
        LOCAL_CLIENT_SYSTEM,
        PLAYER_CHAT
    }

    public enum SuppressionCategory {
        NONE,
        PROMOTIONAL,
        VISUAL_EFFECTS_WARNING
    }

    public record MessageInput(
            MessageOrigin origin,
            String plainText,
            Collection<String> translationKeys,
            Collection<String> clickUrls
    ) {
        public MessageInput {
            plainText = plainText == null ? "" : plainText;
            translationKeys = translationKeys == null ? List.of() : List.copyOf(translationKeys);
            clickUrls = clickUrls == null ? List.of() : List.copyOf(clickUrls);
        }
    }

    public record ConfigSnapshot(
            boolean enabled,
            boolean suppressPromotionalMessages,
            boolean suppressRepeatedOnboardingHints,
            int startupWindowSeconds,
            boolean visualNoticeDelivered
    ) {}

    public record FilterDecision(boolean suppress, SuppressionCategory category, String ruleId) {
        public static final FilterDecision PASS = new FilterDecision(false, SuppressionCategory.NONE, "pass");
    }

    public static final class Diagnostics {
        private int suppressedPromotional;
        private int suppressedVisualWarning;
        private int passedInWindow;

        public synchronized void record(FilterDecision decision) {
            if (!decision.suppress()) {
                passedInWindow++;
                return;
            }
            switch (decision.category()) {
                case PROMOTIONAL -> suppressedPromotional++;
                case VISUAL_EFFECTS_WARNING -> suppressedVisualWarning++;
                case NONE -> passedInWindow++;
            }
        }

        public synchronized void reset() {
            suppressedPromotional = 0;
            suppressedVisualWarning = 0;
            passedInWindow = 0;
        }

        public synchronized int suppressedPromotional() {
            return suppressedPromotional;
        }

        public synchronized int suppressedVisualWarning() {
            return suppressedVisualWarning;
        }

        public synchronized int totalSuppressed() {
            return suppressedPromotional + suppressedVisualWarning;
        }

        public synchronized int passedInWindow() {
            return passedInWindow;
        }
    }

    private static final Pattern FORMATTING_CODES = Pattern.compile("\u00a7[0-9a-fk-orA-FK-OR]");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    private static final String MAN_KOFI_EXACT = "join our kofi and get early access to new updates!";
    private static final String SECURITYCRAFT_KEY = "messages.securitycraft:thanks";
    private static final Set<String> SECURITYCRAFT_PROMOTIONAL_TIPS = Set.of(
            "messages.securitycraft:tip.scHelp",
            "messages.securitycraft:tip.discord",
            "messages.securitycraft:tip.patreon",
            "messages.securitycraft:tip.scserver"
    );

    private static final Set<String> ANOMALY_WARNING_LINES = Set.of(
            "\u00a7e\u26a0WARNING\u26a0",
            "\u00a76This mod contains effects that may be harmful to people with sensitive vision. If that's the case, find this file and open it:",
            "(Your minecraft folder)\\config\\anomaly_client.toml",
            "\u00a76In the [Effects] category, set: anxiety = false, and restart the game."
    );

    private final Diagnostics diagnostics = new Diagnostics();
    private Set<String> activeTargetMods = Collections.emptySet();
    private boolean enforceInstalledMods = false;
    private boolean sessionActive = false;
    private long sessionJoinedAtMs = 0L;

    public synchronized void setInstalledTargetMods(Collection<String> loadedModIds) {
        if (loadedModIds == null) {
            this.activeTargetMods = Collections.emptySet();
            this.enforceInstalledMods = false;
            return;
        }
        Set<String> mods = new HashSet<>();
        for (String id : loadedModIds) {
            if (id != null && !id.isBlank()) {
                mods.add(id.toLowerCase(Locale.ROOT));
            }
        }
        this.activeTargetMods = Collections.unmodifiableSet(mods);
        this.enforceInstalledMods = true;
    }

    public synchronized void onSessionStart(long nowMs) {
        this.sessionActive = true;
        this.sessionJoinedAtMs = nowMs;
        this.diagnostics.reset();
    }

    public synchronized void onSessionEnd() {
        this.sessionActive = false;
        this.sessionJoinedAtMs = 0L;
    }

    public synchronized boolean isSessionActive() {
        return sessionActive;
    }

    public Diagnostics diagnostics() {
        return diagnostics;
    }

    public synchronized boolean inWindow(long nowMs, int seconds) {
        long elapsed = nowMs - sessionJoinedAtMs;
        return sessionActive && seconds > 0 && elapsed >= 0 && elapsed <= seconds * 1000L;
    }

    public synchronized FilterDecision evaluate(MessageInput input, ConfigSnapshot config, long nowMs) {
        if (input == null || config == null || !config.enabled()) {
            return FilterDecision.PASS;
        }
        if (input.origin() == MessageOrigin.PLAYER_CHAT) {
            return FilterDecision.PASS;
        }
        if (!inWindow(nowMs, config.startupWindowSeconds())) {
            return FilterDecision.PASS;
        }

        FilterDecision decision = classify(input, config);
        diagnostics.record(decision);
        return decision;
    }

    private FilterDecision classify(MessageInput input, ConfigSnapshot config) {
        // 1. The Man From The Fog promotional Ko-fi tellraw
        if (config.suppressPromotionalMessages()
                && input.origin() == MessageOrigin.SERVER_SYSTEM_CHAT
                && isModAllowed("man")) {
            if (input.translationKeys().isEmpty() && input.plainText().length() <= 256
                    && input.plainText().length() >= MAN_KOFI_EXACT.length()
                    && normalizeText(input.plainText()).equals(MAN_KOFI_EXACT)) {
                return new FilterDecision(true, SuppressionCategory.PROMOTIONAL, "man:kofi_promo");
            }
        }

        if (config.suppressPromotionalMessages()
                && isModAllowed("securitycraft")
                && input.origin() == MessageOrigin.LOCAL_CLIENT_SYSTEM
                && input.translationKeys().contains(SECURITYCRAFT_KEY)
                && input.translationKeys().stream().anyMatch(SECURITYCRAFT_PROMOTIONAL_TIPS::contains)
                && input.translationKeys().stream().allMatch(key ->
                        SECURITYCRAFT_KEY.equals(key) || "messages.securitycraft:tip".equals(key)
                                || SECURITYCRAFT_PROMOTIONAL_TIPS.contains(key))) {
            return new FilterDecision(true, SuppressionCategory.PROMOTIONAL, "securitycraft:promotional_tip");
        }

        // Only the Anomaly 2.0.0b32 lines verified from the local-world login path.
        if (config.suppressRepeatedOnboardingHints()
                && config.visualNoticeDelivered()
                && input.origin() == MessageOrigin.SERVER_SYSTEM_CHAT
                && input.translationKeys().isEmpty()
                && input.clickUrls().isEmpty()
                && isModAllowed("anomaly_rephased")
                && ANOMALY_WARNING_LINES.contains(input.plainText())) {
            return new FilterDecision(true, SuppressionCategory.VISUAL_EFFECTS_WARNING, "anomaly_rephased:visual_warning");
        }

        return FilterDecision.PASS;
    }

    private boolean isModAllowed(String modId) {
        return !enforceInstalledMods || activeTargetMods.contains(modId);
    }

    public static String normalizeText(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String stripped = FORMATTING_CODES.matcher(raw).replaceAll("");
        return MULTI_WHITESPACE.matcher(stripped).replaceAll(" ").trim().toLowerCase(Locale.ROOT);
    }
}
