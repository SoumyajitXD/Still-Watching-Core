/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.screen;

import com.soumyajitxd.stillwatchingcore.client.quietarrival.VisualEffectsNoticeState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Prominent, pause-safe first-run accessibility & onboarding advisory replacing repetitive
 * world-entry chat warnings once reliably presented to the player.
 * Never mutates Anomaly Rephased or Simple Voice Chat settings on the player's behalf.
 */
public final class VisualEffectsNoticeScreen extends Screen {
    private static final int COL_BG = 0xE609090B;
    private static final int COL_PANEL = 0xFF151518;
    private static final int COL_BORDER = 0xFF3A3640;
    private static final int COL_RED = 0xFFA42D38;
    private static final int COL_PARCHMENT = 0xFFD2B7A0;
    private static final int COL_TEXT = 0xFFE7E3DE;
    private static final int COL_MUTED = 0xFF939097;
    private static final int COL_SAGE = 0xFF6F9A78;

    @Nullable
    private final Screen parent;
    private final boolean anxietyActive;
    private boolean deliveryRecorded = false;

    public VisualEffectsNoticeScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.stillwatchingcore.visual_notice"));
        this.parent = parent;
        this.anxietyActive = VisualEffectsNoticeState.isAnomalyAnxietyEnabledReadOnly();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    protected void init() {
        super.init();
        int panelW = Math.min(440, Math.max(260, this.width - 24));
        int panelH = Math.min(268, Math.max(180, this.height - 20));
        int px = (this.width - panelW) / 2;
        int py = (this.height - panelH) / 2;

        int btnW = Math.min(180, (panelW - 36) / 2);
        int btnY = py + panelH - 30;

        this.addRenderableWidget(Button.builder(
                Component.literal("I Understand — Continue"),
                btn -> acknowledgeAndClose()
        ).bounds(px + panelW - btnW - 14, btnY, btnW, 20).build());

        this.addRenderableWidget(Button.builder(
                Component.literal(parent instanceof QuestBookScreen ? "Back to Archive" : "Open Archive"),
                btn -> {
                    VisualEffectsNoticeState.markNoticeDelivered();
                    deliveryRecorded = true;
                    if (this.minecraft != null) {
                        this.minecraft.setScreen(parent instanceof QuestBookScreen ? parent : new QuestBookScreen());
                    }
                }
        ).bounds(px + 14, btnY, Math.min(120, btnW), 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, COL_BG);

        int panelW = Math.min(440, Math.max(260, this.width - 24));
        int panelH = Math.min(268, Math.max(180, this.height - 20));
        int px = (this.width - panelW) / 2;
        int py = (this.height - panelH) / 2;

        graphics.fill(px, py, px + panelW, py + panelH, COL_PANEL);
        graphics.fill(px, py, px + panelW, py + 2, COL_RED);
        graphics.fill(px, py + panelH - 1, px + panelW, py + panelH, COL_BORDER);
        graphics.fill(px, py, px + 1, py + panelH, COL_BORDER);
        graphics.fill(px + panelW - 1, py, px + panelW, py + panelH, COL_BORDER);

        if (!deliveryRecorded) {
            VisualEffectsNoticeState.markNoticeDelivered();
            deliveryRecorded = true;
        }

        int x = px + 16;
        int innerW = panelW - 32;
        int y = py + 14;

        graphics.drawString(this.font, "STILL WATCHING — FIELD ADVISORY", x, y, COL_RED, false);
        y += 12;
        graphics.drawString(this.font, "Visual Effects & Audio Setup Notice", x, y, COL_PARCHMENT, false);
        y += 16;

        List<String> paragraphs = new ArrayList<>();
        paragraphs.add("Anomaly Rephased includes screen-distorting anxiety effects that may affect players with sensitive vision.");
        paragraphs.add("Current setting in config\\anomaly_client.toml: anxiety = " + anxietyActive + " (unchanged by Core).");
        paragraphs.add("To disable these effects: open (Your Minecraft folder)\\config\\anomaly_client.toml, under [Effects] set anxiety = false, save, and restart Minecraft.");
        paragraphs.add("Voice Chat: Press V anytime to open Simple Voice Chat setup and microphone privacy controls.");

        int gap = panelH < 215 ? 3 : 5;
        for (int idx = 0; idx < paragraphs.size(); idx++) {
            int color = idx == 1 ? (anxietyActive ? COL_PARCHMENT : COL_SAGE)
                    : (idx == 3 ? COL_MUTED : COL_TEXT);
            for (FormattedCharSequence line : this.font.split(Component.literal(paragraphs.get(idx)), innerW)) {
                if (y + 10 > py + panelH - 36) {
                    break;
                }
                graphics.drawString(this.font, line, x, y, color, false);
                y += 10;
            }
            y += gap;
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        acknowledgeAndClose();
    }

    private void acknowledgeAndClose() {
        VisualEffectsNoticeState.markNoticeDelivered();
        deliveryRecorded = true;
        if (this.minecraft != null) {
            this.minecraft.setScreen(parent);
        }
    }
}
