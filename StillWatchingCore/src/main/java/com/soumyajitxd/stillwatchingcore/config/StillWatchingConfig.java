/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.config;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.compat.ModEnvironment;
import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
import com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Common and client configuration for Still Watching Core.
 */
@Mod.EventBusSubscriber(modid = StillWatchingCore.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StillWatchingConfig {
    public enum NotificationAnchor {
        TOP_LEFT,
        TOP_CENTER,
        TOP_RIGHT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT
    }

    private static final ForgeConfigSpec.Builder COMMON_BUILDER = new ForgeConfigSpec.Builder();

    private static final ForgeConfigSpec.BooleanValue QUEST_SYSTEM_ENABLED = COMMON_BUILDER
            .comment("Enable the native Still Watching Core quest progression and detector system.")
            .define("questSystemEnabled", true);

    private static final ForgeConfigSpec.BooleanValue SHOW_SURVIVOR_WELCOME = COMMON_BUILDER
            .comment("Opt in to the Still Watching greeting, once per player per world. Enable only on intended instances or servers.")
            .define("showSurvivorWelcome", false);

    private static final ForgeConfigSpec.BooleanValue REWARD_CLAIMING_ENABLED = COMMON_BUILDER
            .comment("Allow players to claim quest rewards from the Still Watching quest book.")
            .define("rewardClaimingEnabled", true);

    private static final ForgeConfigSpec.BooleanValue DIAGNOSTIC_LOGGING = COMMON_BUILDER
            .comment("Enable additional diagnostic logging for quest loading, progression, and detectors.")
            .define("diagnosticLogging", false);

    private static final ForgeConfigSpec.BooleanValue STRICT_VALIDATION_MODE = COMMON_BUILDER
            .comment("Reject invalid quest definition reloads and retain the previous valid snapshot.")
            .define("strictValidationMode", true);

    private static final ForgeConfigSpec.IntValue RECONCILIATION_INTERVAL_TICKS = COMMON_BUILDER
            .comment("Interval (in server ticks) for bounded active-objective reconciliation (e.g. survive/inventory fallback).")
            .defineInRange("reconciliationIntervalTicks", 40, 10, 1200);

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> ADDITIONAL_HOSTILE_ENTITIES = COMMON_BUILDER
            .comment("Additional entity type IDs (e.g. 'modid:custom_stalker') treated as qualifying hostile mobs.")
            .defineListAllowEmpty("additionalHostileEntities", Collections.emptyList(), StillWatchingConfig::isValidResourceLocation);

    private static final ForgeConfigSpec.ConfigValue<List<? extends String>> EXCLUDED_HOSTILE_ENTITIES = COMMON_BUILDER
            .comment("Entity type IDs excluded from qualifying hostile mobs even if they implement Enemy.")
            .defineListAllowEmpty("excludedHostileEntities", Collections.emptyList(), StillWatchingConfig::isValidResourceLocation);

    private static final ForgeConfigSpec.BooleanValue OVERWATCH_DIAGNOSTICS_ENABLED = COMMON_BUILDER
            .comment("Enable Overwatch Diagnostics sampling on startup (can also be toggled via /stillwatchingcore diagnostics).")
            .define("overwatchDiagnosticsEnabled", false);

    private static final ForgeConfigSpec.BooleanValue COMPAT_COMPILIUM_BOUNDARY = COMMON_BUILDER
            .comment("Enable Compilium/Embeddium/Oculus rendering ownership boundary coordination.")
            .define("compatCompiliumBoundaryEnabled", true);

    private static final ForgeConfigSpec.BooleanValue COMPAT_HORROR_ECOSYSTEM = COMMON_BUILDER
            .comment("Enable optional Still Watching horror mod ecosystem discovery.")
            .define("compatHorrorEcosystemEnabled", true);

    private static final ForgeConfigSpec.BooleanValue COMPAT_WORLDGEN_ADVISORY = COMMON_BUILDER
            .comment("Enable read-only worldgen and structure compatibility advisories.")
            .define("compatWorldgenAdvisoryEnabled", true);

    private static final ForgeConfigSpec.BooleanValue COMPAT_HUD_COORDINATION = COMMON_BUILDER
            .comment("Enable client HUD overlay coordination (e.g. avoiding Xaero's Minimap).")
            .define("compatHudCoordinationEnabled", true);

    private static final ForgeConfigSpec.BooleanValue COMPAT_BUILTIN_PACKS = COMMON_BUILDER
            .comment("Enable version-gated built-in compatibility datapacks (C1 when opted in, C2).")
            .define("compatBuiltInPacksEnabled", true);

    private static final ForgeConfigSpec.BooleanValue COMPAT_KNOCKER_TAG_OVERRIDE = COMMON_BUILDER
            .comment("Opt-in: enable the C1 built-in datapack overriding minecraft:enchantable/durability for the_knocker 1.5.x.")
            .define("compatKnockerTagOverrideEnabled", false);

    private static final ForgeConfigSpec.BooleanValue PACK_HOST_GUARDRAIL_ADVISORY = COMMON_BUILDER
            .comment("Log a one-time read-only advisory on server start when constrained hosts (<= 8 GB RAM) use high simulation distance or -Xmx ratio.")
            .define("packHostGuardrailAdvisoryEnabled", true);

    public static final ForgeConfigSpec COMMON_SPEC = COMMON_BUILDER.build();

    private static final ForgeConfigSpec.Builder CLIENT_BUILDER = new ForgeConfigSpec.Builder();

    private static final ForgeConfigSpec.BooleanValue NOTIFICATIONS_ENABLED = CLIENT_BUILDER
            .comment("Display lightweight horror-dossier notifications when quests unlock or complete.")
            .define("notificationsEnabled", true);

    private static final ForgeConfigSpec.BooleanValue NOTIFICATION_SOUNDS = CLIENT_BUILDER
            .comment("Play a sound when a quest notification appears.")
            .define("notificationSoundsEnabled", true);
    private static final ForgeConfigSpec.DoubleValue NOTIFICATION_VOLUME = CLIENT_BUILDER
            .comment("Notification sound volume, also subject to Minecraft sound settings.")
            .defineInRange("notificationVolume", 0.6D, 0.0D, 1.0D);
    private static final ForgeConfigSpec.BooleanValue INTERFACE_SOUNDS = CLIENT_BUILDER
            .comment("Enable optional archive interface sounds.")
            .define("interfaceSoundsEnabled", true);
    private static final ForgeConfigSpec.IntValue NOTIFICATION_DURATION = CLIENT_BUILDER
            .comment("Notification display duration in milliseconds.")
            .defineInRange("notificationDurationMs", 4000, 1500, 12000);

    private static final ForgeConfigSpec.BooleanValue TRACKING_HUD_ENABLED = CLIENT_BUILDER
            .comment("Display the tracked quest objective HUD overlay during gameplay.")
            .define("trackingHudEnabled", true);

    private static final ForgeConfigSpec.BooleanValue REDUCED_ANIMATIONS = CLIENT_BUILDER
            .comment("Reduce UI slide/fade animations in the quest book and notifications.")
            .define("reducedAnimations", false);

    private static final ForgeConfigSpec.BooleanValue REMEMBER_VIEWPORT_PER_CHAPTER = CLIENT_BUILDER
            .comment("Remember pan and zoom positions per chapter while the session is active.")
            .define("rememberViewportPerChapter", true);

    private static final ForgeConfigSpec.EnumValue<NotificationAnchor> NOTIFICATION_ANCHOR = CLIENT_BUILDER
            .comment("Screen anchor for quest completion notifications (BOTTOM_RIGHT avoids top-left minimaps and FPS counters).")
            .defineEnum("notificationAnchor", NotificationAnchor.BOTTOM_RIGHT);

    private static final ForgeConfigSpec.IntValue NOTIFICATION_OFFSET_X = CLIENT_BUILDER
            .comment("Horizontal pixel offset applied to quest notifications.")
            .defineInRange("notificationOffsetX", 0, -500, 500);

    private static final ForgeConfigSpec.IntValue NOTIFICATION_OFFSET_Y = CLIENT_BUILDER
            .comment("Vertical pixel offset applied to quest notifications.")
            .defineInRange("notificationOffsetY", 0, -500, 500);

    private static final ForgeConfigSpec.IntValue NOTIFICATION_SAFE_MARGIN = CLIENT_BUILDER
            .comment("Safe screen-edge margin in pixels for quest notifications.")
            .defineInRange("notificationSafeMargin", 8, 0, 64);

    private static final ForgeConfigSpec.BooleanValue QUIET_ARRIVAL_ENABLED = CLIENT_BUILDER
            .comment("Enable Quiet Arrival to filter repetitive third-party promotional and onboarding chat spam on world join.")
            .define("quietArrivalEnabled", true);

    private static final ForgeConfigSpec.BooleanValue QUIET_ARRIVAL_PACK_SCOPED = CLIENT_BUILDER
            .comment("Only activate Quiet Arrival automatically when the Still Watching Next mod ecosystem is present (leave true for standalone pass-through).")
            .define("quietArrivalPackScoped", true);

    private static final ForgeConfigSpec.BooleanValue SUPPRESS_PROMOTIONAL_MESSAGES = CLIENT_BUILDER
            .comment("Suppress known promotional startup announcements (e.g. Ko-fi/server tips) during the world-join window.")
            .define("suppressPromotionalMessages", true);

    private static final ForgeConfigSpec.BooleanValue SUPPRESS_REPEATED_ONBOARDING_HINTS = CLIENT_BUILDER
            .comment("Suppress the verified Anomaly Rephased warning in local worlds only after the replacement notice is acknowledged.")
            .define("suppressRepeatedOnboardingHints", true);

    private static final ForgeConfigSpec.BooleanValue SHOW_VISUAL_EFFECTS_ADVISORY = CLIENT_BUILDER
            .comment("Show a prominent first-run Visual Effects notice when Anomaly Rephased is installed.")
            .define("showVisualEffectsAdvisory", true);

    private static final ForgeConfigSpec.IntValue STARTUP_ANNOUNCEMENT_WINDOW_SECONDS = CLIENT_BUILDER
            .comment("Seconds after world join during which Quiet Arrival evaluates startup announcements.")
            .defineInRange("startupAnnouncementWindowSeconds", 30, 5, 120);

    public static final ForgeConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    // Common cached values
    public static volatile boolean questSystemEnabled = true;
    public static volatile boolean showSurvivorWelcome = false;
    public static volatile boolean rewardClaimingEnabled = true;
    public static volatile boolean diagnosticLogging = false;
    public static volatile boolean strictValidationMode = true;
    public static volatile int reconciliationIntervalTicks = 40;
    public static volatile Set<ResourceLocation> additionalHostileEntities = Collections.emptySet();
    public static volatile Set<ResourceLocation> excludedHostileEntities = Collections.emptySet();
    public static volatile boolean overwatchDiagnosticsEnabled = false;
    public static volatile boolean compatCompiliumBoundaryEnabled = true;
    public static volatile boolean compatHorrorEcosystemEnabled = true;
    public static volatile boolean compatWorldgenAdvisoryEnabled = true;
    public static volatile boolean compatHudCoordinationEnabled = true;
    public static volatile boolean compatBuiltInPacksEnabled = true;
    public static volatile boolean compatKnockerTagOverrideEnabled = false;
    public static volatile boolean packHostGuardrailAdvisoryEnabled = true;

    // Client cached values
    public static volatile boolean notificationsEnabled = true;
    public static volatile boolean notificationSoundsEnabled = true;
    public static volatile double notificationVolume = 0.6D;
    public static volatile boolean interfaceSoundsEnabled = true;
    public static volatile int notificationDurationMs = 4000;
    public static volatile boolean trackingHudEnabled = true;
    public static volatile boolean reducedAnimations = false;
    public static volatile boolean rememberViewportPerChapter = true;
    public static volatile NotificationAnchor notificationAnchor = NotificationAnchor.BOTTOM_RIGHT;
    public static volatile int notificationOffsetX = 0;
    public static volatile int notificationOffsetY = 0;
    public static volatile int notificationSafeMargin = 8;
    public static volatile boolean quietArrivalEnabled = true;
    public static volatile boolean quietArrivalPackScoped = true;
    public static volatile boolean suppressPromotionalMessages = true;
    public static volatile boolean suppressRepeatedOnboardingHints = true;
    public static volatile boolean showVisualEffectsAdvisory = true;
    public static volatile int startupAnnouncementWindowSeconds = 30;

    private StillWatchingConfig() {}

    private static boolean isValidResourceLocation(final Object obj) {
        return obj instanceof String str && ResourceLocation.tryParse(str) != null;
    }

    @SubscribeEvent
    public static void onLoad(final ModConfigEvent event) {
        if (event.getConfig().getSpec() == COMMON_SPEC) {
            questSystemEnabled = QUEST_SYSTEM_ENABLED.get();
            showSurvivorWelcome = SHOW_SURVIVOR_WELCOME.get();
            rewardClaimingEnabled = REWARD_CLAIMING_ENABLED.get();
            diagnosticLogging = DIAGNOSTIC_LOGGING.get();
            strictValidationMode = STRICT_VALIDATION_MODE.get();
            reconciliationIntervalTicks = RECONCILIATION_INTERVAL_TICKS.get();
            additionalHostileEntities = parseResourceLocations(ADDITIONAL_HOSTILE_ENTITIES.get());
            excludedHostileEntities = parseResourceLocations(EXCLUDED_HOSTILE_ENTITIES.get());
            overwatchDiagnosticsEnabled = OVERWATCH_DIAGNOSTICS_ENABLED.get();
            compatCompiliumBoundaryEnabled = COMPAT_COMPILIUM_BOUNDARY.get();
            compatHorrorEcosystemEnabled = COMPAT_HORROR_ECOSYSTEM.get();
            compatWorldgenAdvisoryEnabled = COMPAT_WORLDGEN_ADVISORY.get();
            compatHudCoordinationEnabled = COMPAT_HUD_COORDINATION.get();
            compatBuiltInPacksEnabled = COMPAT_BUILTIN_PACKS.get();
            compatKnockerTagOverrideEnabled = COMPAT_KNOCKER_TAG_OVERRIDE.get();
            packHostGuardrailAdvisoryEnabled = PACK_HOST_GUARDRAIL_ADVISORY.get();
            OverwatchDiagnostics.setActive(overwatchDiagnosticsEnabled);
            CacheLifecycleRegistry.invalidateAll("config_reload");
        } else if (event.getConfig().getSpec() == CLIENT_SPEC) {
            notificationsEnabled = NOTIFICATIONS_ENABLED.get();
            notificationSoundsEnabled = NOTIFICATION_SOUNDS.get();
            notificationVolume = NOTIFICATION_VOLUME.get();
            interfaceSoundsEnabled = INTERFACE_SOUNDS.get();
            notificationDurationMs = NOTIFICATION_DURATION.get();
            trackingHudEnabled = TRACKING_HUD_ENABLED.get();
            reducedAnimations = REDUCED_ANIMATIONS.get();
            rememberViewportPerChapter = REMEMBER_VIEWPORT_PER_CHAPTER.get();
            notificationAnchor = NOTIFICATION_ANCHOR.get();
            notificationOffsetX = NOTIFICATION_OFFSET_X.get();
            notificationOffsetY = NOTIFICATION_OFFSET_Y.get();
            notificationSafeMargin = NOTIFICATION_SAFE_MARGIN.get();
            quietArrivalEnabled = QUIET_ARRIVAL_ENABLED.get();
            quietArrivalPackScoped = QUIET_ARRIVAL_PACK_SCOPED.get();
            suppressPromotionalMessages = SUPPRESS_PROMOTIONAL_MESSAGES.get();
            suppressRepeatedOnboardingHints = SUPPRESS_REPEATED_ONBOARDING_HINTS.get();
            showVisualEffectsAdvisory = SHOW_VISUAL_EFFECTS_ADVISORY.get();
            startupAnnouncementWindowSeconds = STARTUP_ANNOUNCEMENT_WINDOW_SECONDS.get();
        }
    }

    public static boolean isQuietArrivalActive(ModEnvironment env) {
        if (!quietArrivalEnabled || env == null) {
            return false;
        }
        if (!quietArrivalPackScoped) {
            return true;
        }
        return env.isModLoaded("man")
                || env.isModLoaded("anomaly_rephased")
                || env.isModLoaded("watching")
                || env.isModLoaded("the_knocker");
    }

    private static Set<ResourceLocation> parseResourceLocations(List<? extends String> raw) {
        Set<ResourceLocation> parsed = new HashSet<>();
        for (String entry : raw) {
            ResourceLocation rl = ResourceLocation.tryParse(entry);
            if (rl != null) {
                parsed.add(rl);
            }
        }
        return Collections.unmodifiableSet(parsed);
    }
}
