/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.hud;

import com.soumyajitxd.stillwatchingcore.client.ObjectiveText;
import com.soumyajitxd.stillwatchingcore.compat.integrations.HudCompatModule;

import com.soumyajitxd.stillwatchingcore.client.ClientQuestCache;
import com.soumyajitxd.stillwatchingcore.client.notification.QuestNotificationQueue;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/**
 * Lightweight HUD overlays for tracked quest objectives and coalesced dossier notifications.
 */
public final class QuestHudOverlays {
    private static final int COL_BG = 0xCC09090B;
    private static final int COL_PANEL = 0xDD151518;
    private static final int COL_BORDER = 0xFF38353D;
    private static final int COL_ACCENT_RED = 0xFFA42D38;
    private static final int COL_ACCENT_SAGE = 0xFF6F9A78;
    private static final int COL_ACCENT_PARCHMENT = 0xFFD2B7A0;
    private static final int COL_TEXT_PRIMARY = 0xFFE7E3DE;
    private static final int COL_TEXT_MUTED = 0xFF939097;

    public static final IGuiOverlay OVERLAY = QuestHudOverlays::render;

    public record ScreenPos(int x, int y) {}

    private QuestHudOverlays() {}

    public static ScreenPos computeNotificationPosition(
            StillWatchingConfig.NotificationAnchor anchor,
            int screenWidth,
            int screenHeight,
            int boxW,
            int boxH,
            int safeMargin,
            int offsetX,
            int offsetY
    ) {
        int margin = Math.max(0, safeMargin);
        int baseX = switch (anchor) {
            case TOP_LEFT, BOTTOM_LEFT -> margin;
            case TOP_CENTER -> (screenWidth - boxW) / 2;
            case TOP_RIGHT, BOTTOM_RIGHT -> screenWidth - boxW - margin;
        };
        int baseY = switch (anchor) {
            case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> margin;
            case BOTTOM_LEFT, BOTTOM_RIGHT -> screenHeight - boxH - margin;
        };
        int clampedX = Math.max(margin, Math.min(Math.max(margin, screenWidth - boxW - margin), baseX + offsetX));
        int clampedY = Math.max(margin, Math.min(Math.max(margin, screenHeight - boxH - margin), baseY + offsetY));
        return new ScreenPos(clampedX, clampedY);
    }

    private static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }
        Font font = mc.font;

        int notificationBottom = 0;
        if (StillWatchingConfig.notificationsEnabled) {
            notificationBottom = renderNotification(graphics, font, screenWidth, screenHeight);
        }
        if (StillWatchingConfig.trackingHudEnabled && mc.screen == null
                && ClientQuestCache.getPlayerData().getTrackedQuestId() != null) {
            int trackerEdge = trackerRightEdge(screenWidth, HudCompatModule.isXaeroMinimapDetected());
            int margin = Math.max(0, StillWatchingConfig.notificationSafeMargin);
            StillWatchingConfig.NotificationAnchor anchor = StillWatchingConfig.notificationAnchor;
            boolean notificationAtTop = anchor == StillWatchingConfig.NotificationAnchor.TOP_LEFT
                    || anchor == StillWatchingConfig.NotificationAnchor.TOP_CENTER
                    || anchor == StillWatchingConfig.NotificationAnchor.TOP_RIGHT;
            int notificationWidth = Math.min(218, Math.max(100, screenWidth - margin * 2));
            boolean overlapsHorizontally = anchor == StillWatchingConfig.NotificationAnchor.TOP_RIGHT
                    || (anchor == StillWatchingConfig.NotificationAnchor.TOP_LEFT && margin + notificationWidth + 8 > trackerEdge - 180)
                    || (anchor == StillWatchingConfig.NotificationAnchor.TOP_CENTER && (screenWidth + notificationWidth) / 2 + 8 > trackerEdge - 180);
            int trackingY = (notificationAtTop && notificationBottom > 0 && overlapsHorizontally)
                    ? notificationBottom + 8
                    : 8;
            // On compact GUIs temporarily hide the tracker if moving it would cover the crosshair.
            if (!notificationAtTop || !overlapsHorizontally || notificationBottom == 0 || trackingY + 58 < screenHeight / 2 - 8) {
                renderTrackedQuest(graphics, font, trackerEdge, trackingY);
            }
        }
    }

    private static int renderNotification(GuiGraphics graphics, Font font, int screenWidth, int screenHeight) {
        QuestNotificationQueue.Entry entry = QuestNotificationQueue.currentEntry();
        if (entry == null) return 0;
        if (QuestNotificationQueue.consumeSoundPending() && StillWatchingConfig.notificationSoundsEnabled) {
            SoundEvent sound = switch (entry.kind()) {
                case QUEST_COMPLETED -> SoundEvents.EXPERIENCE_ORB_PICKUP;
                case MILESTONE_COMPLETED -> SoundEvents.PLAYER_LEVELUP;
                case CHAPTER_COMPLETED, CAMPAIGN_COMPLETED -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
                case REWARD_CLAIMED -> SoundEvents.ITEM_PICKUP;
            };
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0f,
                    (float) StillWatchingConfig.notificationVolume));
        }
        float progress = QuestNotificationQueue.currentProgressNormalized();
        int margin = Math.max(0, StillWatchingConfig.notificationSafeMargin);
        int boxW = Math.min(218, Math.max(100, screenWidth - margin * 2));
        int textWidth = boxW - 42;
        List<FormattedCharSequence> lines = font.split(Component.literal(entry.title()), textWidth);
        boolean chapter = !entry.chapter().isBlank();
        int fixedHeight = 27 + (chapter ? 9 : 0) + (entry.rewardReady() ? 9 : 0);
        // Keep a long title from covering the crosshair on a small GUI.
        int maxLines = Math.max(1, (Math.max(60, screenHeight / 2 - 16) - fixedHeight) / 10);
        boolean truncated = lines.size() > maxLines;
        int shown = Math.min(lines.size(), maxLines);
        int boxH = fixedHeight + shown * 10;

        StillWatchingConfig.NotificationAnchor anchor = StillWatchingConfig.notificationAnchor;
        ScreenPos pos = computeNotificationPosition(
                anchor, screenWidth, screenHeight, boxW, boxH, margin,
                StillWatchingConfig.notificationOffsetX, StillWatchingConfig.notificationOffsetY
        );
        int x = pos.x();
        int yOffset = 0;
        if (!StillWatchingConfig.reducedAnimations) {
            boolean fromBottom = anchor == StillWatchingConfig.NotificationAnchor.BOTTOM_LEFT
                    || anchor == StillWatchingConfig.NotificationAnchor.BOTTOM_RIGHT;
            int slideDir = fromBottom ? 1 : -1;
            if (progress < 0.12f) yOffset = (int) ((1.0f - progress / 0.12f) * boxH * slideDir);
            else if (progress > 0.88f) yOffset = (int) (((progress - 0.88f) / 0.12f) * boxH * slideDir);
        }
        int y = pos.y() + yOffset;
        int accent = switch (entry.kind()) {
            case QUEST_COMPLETED -> COL_ACCENT_SAGE;
            case MILESTONE_COMPLETED, CHAPTER_COMPLETED, CAMPAIGN_COMPLETED -> 0xFFD5A65C;
            case REWARD_CLAIMED -> COL_ACCENT_PARCHMENT;
        };
        // Layered inset rectangles leave transparent corner pixels, avoiding texture allocations.
        roundedBox(graphics, x, y, boxW, boxH, COL_BORDER);
        roundedBox(graphics, x + 1, y + 1, boxW - 2, boxH - 2, COL_BG);
        graphics.fill(x + 4, y + 5, x + 6, y + boxH - 5, accent);
        ResourceLocation itemId = ResourceLocation.tryParse(entry.itemIcon());
        Item item = itemId == null ? null : ForgeRegistries.ITEMS.getValue(itemId);
        graphics.renderItem(new ItemStack(item == null ? Items.BOOK : item), x + 12, y + 14);
        int tx = x + 34;
        int ty = y + 6;
        graphics.drawString(font, font.plainSubstrByWidth(entry.header(), textWidth), tx, ty, accent, false);
        ty += 11;
        for (int i = 0; i < shown; i++) {
            if (truncated && i == shown - 1) {
                graphics.drawString(font, font.plainSubstrByWidth(entry.title(), Math.max(16, textWidth - 10)) + "...",
                        tx, ty, COL_TEXT_PRIMARY, false);
            } else {
                graphics.drawString(font, lines.get(i), tx, ty, COL_TEXT_PRIMARY, false);
            }
            ty += 10;
        }
        if (chapter) { graphics.drawString(font, font.plainSubstrByWidth(entry.chapter(), textWidth), tx, ty, COL_TEXT_MUTED, false); ty += 9; }
        if (entry.rewardReady()) graphics.drawString(font, "Reward ready", tx, ty, COL_ACCENT_PARCHMENT, false);
        graphics.fill(x + 9, y + boxH - 4, x + 9 + (int) ((boxW - 18) * (1.0f - progress)), y + boxH - 3, accent);
        return Math.max(0, y + boxH);
    }

    private static void roundedBox(GuiGraphics graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x + 3, y, x + w - 3, y + h, color);
        graphics.fill(x + 1, y + 2, x + w - 1, y + h - 2, color);
        graphics.fill(x + 2, y + 1, x + w - 2, y + h - 1, color);
        graphics.fill(x, y + 3, x + w, y + h - 3, color);
    }

    // Leave the top-right map and vanilla toast lane free on wide GUIs.
    static int trackerRightEdge(int width, boolean minimap) {
        return minimap && width >= 368 ? width - 176 : width;
    }

    private static void renderTrackedQuest(GuiGraphics graphics, Font font, int screenWidth, int y) {
        ResourceLocation trackedId = ClientQuestCache.getPlayerData().getTrackedQuestId();
        if (trackedId == null) {
            return;
        }
        QuestDefinition quest = ClientQuestCache.getSnapshot().getQuest(trackedId);
        if (quest == null) {
            return;
        }
        QuestState state = ClientQuestCache.getQuestState(quest);
        QuestProgressRecord rec = ClientQuestCache.getPlayerData().getRecord(trackedId);

        int maxShown = Math.min(3, quest.objectives().size());
        int boxW = 172;
        int boxH = 22 + maxShown * 12;
        int x = screenWidth - boxW - 8;

        graphics.fill(x, y, x + boxW, y + boxH, COL_PANEL);
        graphics.fill(x, y, x + 2, y + boxH, state.isCompletedOrClaimed() ? COL_ACCENT_SAGE : COL_ACCENT_RED);
        graphics.fill(x, y, x + boxW, y + 1, COL_BORDER);
        graphics.fill(x, y + boxH - 1, x + boxW, y + boxH, COL_BORDER);

        String title = font.plainSubstrByWidth(quest.title(), boxW - 12);
        graphics.drawString(font, title, x + 7, y + 5, COL_ACCENT_PARCHMENT, false);

        int lineY = y + 17;
        for (int i = 0; i < maxShown; i++) {
            ObjectiveDefinition obj = quest.objectives().get(i);
            long cur = rec != null ? rec.getObjectiveProgress(obj.id()) : 0L;
            String label = ObjectiveText.describe(obj);
            String progressText = cur + "/" + obj.target();
            int progW = font.width(progressText);
            String trimmedLabel = font.plainSubstrByWidth(label, boxW - progW - 16);
            int color = cur >= obj.target() ? COL_ACCENT_SAGE : COL_TEXT_MUTED;
            graphics.drawString(font, trimmedLabel, x + 7, lineY, color, false);
            graphics.drawString(font, progressText, x + boxW - progW - 6, lineY,
                    cur >= obj.target() ? COL_ACCENT_SAGE : COL_TEXT_PRIMARY, false);
            lineY += 12;
        }
    }
}
