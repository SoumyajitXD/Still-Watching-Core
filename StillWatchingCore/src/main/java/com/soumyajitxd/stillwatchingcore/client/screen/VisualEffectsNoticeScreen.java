/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.screen;

import com.soumyajitxd.stillwatchingcore.client.quietarrival.VisualEffectsNoticeState;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** Presents the accessibility instructions before acknowledgement can silence repeat warnings. */
public final class VisualEffectsNoticeScreen extends Screen {
    private static final int LINE_HEIGHT = 11;
    private static final int PANEL_PADDING = 10;
    private static final Component HAZARD = Component.literal(
            "Anomaly Rephased includes anxiety effects that may be harmful to people with sensitive vision.");
    private static final Component CONFIG_PATH = Component.literal(
            "Open config/anomaly_client.toml in this Minecraft instance.");
    private static final Component INSTRUCTIONS = Component.literal(
            "Under [Effects], set anxiety = false. Save the file and restart Minecraft.");

    @Nullable
    private final Screen parent;
    private final List<FormattedCharSequence> lines = new ArrayList<>();
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int scroll;
    private int visibleLines;
    private int seenLines;
    private Button acknowledge;
    private Button archive;
    private boolean saveFailed;

    public VisualEffectsNoticeScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.stillwatchingcore.visual_notice"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    protected void init() {
        panelWidth = Math.max(1, Math.min(440, width - 12));
        panelHeight = Math.max(1, Math.min(240, height - 12));
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        visibleLines = Math.max(0, (panelHeight - 69) / LINE_HEIGHT);
        int lineWidth = Math.max(1, panelWidth - 2 * PANEL_PADDING);
        lines.clear();
        appendParagraph(HAZARD, lineWidth);
        appendParagraph(CONFIG_PATH, lineWidth);
        appendParagraph(INSTRUCTIONS, lineWidth);
        appendParagraph(Component.literal(
                "Simple Voice Chat setup and microphone controls are available through its keybind."),
                lineWidth);
        lines.remove(lines.size() - 1);
        scroll = 0;
        seenLines = 0;

        int buttonWidth = Math.max(1, Math.min(150, (lineWidth - 6) / 2));
        int buttonY = panelY + panelHeight - 26;
        acknowledge = addRenderableWidget(Button.builder(Component.literal("I understand"), button -> {
            if (VisualEffectsNoticeState.markNoticeDelivered()) {
                onClose();
            } else {
                saveFailed = true;
            }
        }).bounds(panelX + panelWidth - PANEL_PADDING - buttonWidth, buttonY, buttonWidth, 20).build());
        boolean fromArchive = parent instanceof QuestBookScreen;
        archive = addRenderableWidget(Button.builder(Component.literal(fromArchive ? "Back to Archive" : "Open Archive"),
                button -> {
                    if (minecraft != null) {
                        minecraft.setScreen(fromArchive ? parent : new QuestBookScreen());
                    }
                }).bounds(panelX + PANEL_PADDING, buttonY, buttonWidth, 20).build());
        acknowledge.active = false;
        archive.visible = !(parent instanceof TitleScreen);
        archive.active = false;
    }

    private void appendParagraph(Component paragraph, int maxWidth) {
        lines.addAll(font.split(paragraph, maxWidth));
        lines.add(FormattedCharSequence.EMPTY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xF009090B);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + panelHeight, 0xFF151518);
        graphics.fill(panelX, panelY, panelX + panelWidth, panelY + 2, 0xFFB44B52);

        int textX = panelX + PANEL_PADDING;
        int titleY = panelY + 9;
        int lineWidth = Math.max(1, panelWidth - 2 * PANEL_PADDING);
        graphics.drawString(font, font.plainSubstrByWidth(getTitle().getString(), lineWidth), textX, titleY,
                0xFFD2B7A0, false);

        int limit = Math.min(scroll + visibleLines, lines.size());
        for (int i = scroll; i < limit; i++) {
            graphics.drawString(font, lines.get(i), textX, panelY + 27 + (i - scroll) * LINE_HEIGHT,
                    0xFFF2E7DC, false);
        }
        // Count only a contiguous prefix actually drawn. Jumping straight to the bottom cannot acknowledge unseen text.
        if (scroll <= seenLines) {
            seenLines = Math.max(seenLines, limit);
        }
        acknowledge.active = seenLines >= lines.size();
        archive.active = archive.visible && acknowledge.active;
        if (saveFailed || lines.size() > visibleLines) {
            String hint = font.plainSubstrByWidth(saveFailed
                    ? "Could not save acknowledgement. Retry." : "Scroll or use Up / Down to read", lineWidth);
            graphics.drawString(font, hint, textX, panelY + panelHeight - 38, 0xFFC2B4A8, false);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (visibleLines > 0 && lines.size() > visibleLines && amount != 0) {
            scrollLines(amount < 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if ((key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) && visibleLines > 0) {
            scrollLines(key == GLFW.GLFW_KEY_DOWN ? 1 : -1);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    private void scrollLines(int delta) {
        scroll = Math.max(0, Math.min(lines.size() - visibleLines, scroll + delta));
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.setScreen(parent);
        }
    }
}
