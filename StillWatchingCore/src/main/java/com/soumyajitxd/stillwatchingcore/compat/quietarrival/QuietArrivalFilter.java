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
        ONBOARDING_HINT,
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
        private int suppressedOnboarding;
        private int suppressedVisualWarning;
        private int passedInWindow;

        public synchronized void record(FilterDecision decision) {
            if (!decision.suppress()) {
                passedInWindow++;
                return;
            }
            switch (decision.category()) {
                case PROMOTIONAL -> suppressedPromotional++;
                case ONBOARDING_HINT -> suppressedOnboarding++;
                case VISUAL_EFFECTS_WARNING -> suppressedVisualWarning++;
                case NONE -> passedInWindow++;
            }
        }

        public synchronized void reset() {
            suppressedPromotional = 0;
            suppressedOnboarding = 0;
            suppressedVisualWarning = 0;
            passedInWindow = 0;
        }

        public synchronized int suppressedPromotional() {
            return suppressedPromotional;
        }

        public synchronized int suppressedOnboarding() {
            return suppressedOnboarding;
        }

        public synchronized int suppressedVisualWarning() {
            return suppressedVisualWarning;
        }

        public synchronized int totalSuppressed() {
            return suppressedPromotional + suppressedOnboarding + suppressedVisualWarning;
        }

        public synchronized int passedInWindow() {
            return passedInWindow;
        }
    }

    private static final Pattern FORMATTING_CODES = Pattern.compile("\u00a7[0-9a-fk-orA-FK-OR]");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    private static final String MAN_KOFI_EXACT = "join our kofi and get early access to new updates!";
    private static final String MAN_KOFI_URL = "https://ko-fi.com/mproductions";

    private static final String SECURITYCRAFT_KEY = "messages.securitycraft:thanks";
    private static final String SECURITYCRAFT_PREFIX = "[securitycraft] thanks for using securitycraft v";
    private static final List<String> SECURITYCRAFT_TIP_SNIPPETS = List.of(
            "check out geforce's patreon",
            "join our discord server",
            "the official securitycraft minecraft server is back",
            "securitycraft.nodecraft.gg",
            "type /sc help",
            "version of securitycraft is outdated"
    );

    private static final String VOICECHAT_SETUP_KEY = "message.voicechat.set_up";
    private static final Pattern VOICECHAT_SETUP_FALLBACK = Pattern.compile(
            "^\\[simple voice chat]\\s+press\\s+.+\\s+to set up$",
            Pattern.CASE_INSENSITIVE
    );

    private static final String ANOMALY_LINE_1 = "⚠warning⚠";
    private static final String ANOMALY_LINE_1_ALT = "?warning?";
    private static final String ANOMALY_LINE_2 =
            "this mod contains effects that may be harmful to people with sensitive vision. if that's the case, find this file and open it:";
    private static final String ANOMALY_LINE_3 = "(your minecraft folder)\\config\\anomaly_client.toml";
    private static final String ANOMALY_LINE_4 = "in the [effects] category, set: anxiety = false, and restart the game.";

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

    public synchronized FilterDecision evaluate(MessageInput input, ConfigSnapshot config, long nowMs) {
        if (input == null || config == null || !config.enabled()) {
            return FilterDecision.PASS;
        }
        if (input.origin() == MessageOrigin.PLAYER_CHAT) {
            return FilterDecision.PASS;
        }
        if (!sessionActive || config.startupWindowSeconds() <= 0) {
            return FilterDecision.PASS;
        }
        long elapsedMs = nowMs - sessionJoinedAtMs;
        long windowMs = (long) config.startupWindowSeconds() * 1000L;
        if (elapsedMs < 0L || elapsedMs > windowMs) {
            return FilterDecision.PASS;
        }

        FilterDecision decision = classify(input, config);
        diagnostics.record(decision);
        return decision;
    }

    private FilterDecision classify(MessageInput input, ConfigSnapshot config) {
        String normalized = normalizeText(input.plainText());

        // 1. The Man From The Fog promotional Ko-fi tellraw
        if (config.suppressPromotionalMessages()
                && input.origin() == MessageOrigin.SERVER_SYSTEM_CHAT
                && isModAllowed("man")) {
            boolean textMatch = normalized.equals(MAN_KOFI_EXACT);
            boolean urlMatch = containsIgnoreCase(input.clickUrls(), MAN_KOFI_URL)
                    && normalized.contains("kofi");
            if (textMatch || urlMatch) {
                return new FilterDecision(true, SuppressionCategory.PROMOTIONAL, "man:kofi_promo");
            }
        }

        // 2. SecurityCraft welcome/tip promotion (fallback if sayThanksMessage is still true)
        if (config.suppressPromotionalMessages() && isModAllowed("securitycraft")) {
            if (containsExactKey(input.translationKeys(), SECURITYCRAFT_KEY)) {
                return new FilterDecision(true, SuppressionCategory.PROMOTIONAL, "securitycraft:thanks_key");
            }
            if (normalized.startsWith(SECURITYCRAFT_PREFIX) && containsAny(normalized, SECURITYCRAFT_TIP_SNIPPETS)) {
                return new FilterDecision(true, SuppressionCategory.PROMOTIONAL, "securitycraft:thanks_text");
            }
        }

        // 3. Simple Voice Chat repeated onboarding chat reminder (leaves keybind & wizard intact)
        if (config.suppressRepeatedOnboardingHints()
                && input.origin() == MessageOrigin.LOCAL_CLIENT_SYSTEM
                && isModAllowed("voicechat")) {
            if (containsExactKey(input.translationKeys(), VOICECHAT_SETUP_KEY)
                    || VOICECHAT_SETUP_FALLBACK.matcher(normalized).matches()) {
                return new FilterDecision(true, SuppressionCategory.ONBOARDING_HINT, "voicechat:setup_hint");
            }
        }

        // 4. Anomaly Rephased 4-line visual warning (ONLY after replacement notice delivered)
        if (config.suppressRepeatedOnboardingHints()
                && config.visualNoticeDelivered()
                && input.origin() == MessageOrigin.SERVER_SYSTEM_CHAT
                && isModAllowed("anomaly_rephased")) {
            if (normalized.equals(ANOMALY_LINE_1)
                    || normalized.equals(ANOMALY_LINE_1_ALT)
                    || normalized.equals(ANOMALY_LINE_2)
                    || normalized.equals(ANOMALY_LINE_3)
                    || normalized.equals(ANOMALY_LINE_4)) {
                return new FilterDecision(true, SuppressionCategory.VISUAL_EFFECTS_WARNING, "anomaly_rephased:visual_warning");
            }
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

    private static boolean containsExactKey(Collection<String> keys, String expected) {
        for (String key : keys) {
            if (expected.equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsIgnoreCase(Collection<String> values, String expected) {
        for (String value : values) {
            if (value != null && value.equalsIgnoreCase(expected)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAny(String haystack, List<String> needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
