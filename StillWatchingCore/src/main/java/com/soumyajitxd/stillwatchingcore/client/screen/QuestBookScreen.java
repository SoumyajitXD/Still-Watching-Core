/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.soumyajitxd.stillwatchingcore.client.ClientQuestCache;
import com.soumyajitxd.stillwatchingcore.client.render.QuestGraphMath;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.network.StillWatchingNetwork;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SClaimRewardPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SRequestSnapshotPacket;
import com.soumyajitxd.stillwatchingcore.network.packet.C2SSetTrackedQuestPacket;
import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestIcon;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestNodeStyle;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestRegistrySnapshot;
import com.soumyajitxd.stillwatchingcore.quest.definition.RewardDefinition;
import com.soumyajitxd.stillwatchingcore.quest.progression.PlayerQuestData;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressRecord;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestProgressionEngine;
import com.soumyajitxd.stillwatchingcore.quest.progression.QuestState;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Original Still Watching investigation-dossier quest book screen.
 */
public final class QuestBookScreen extends Screen {
    private static final int COL_BG = 0xFF09090B;
    private static final int COL_PANEL = 0xFF151518;
    private static final int COL_RAISED = 0xFF202024;
    private static final int COL_BORDER = 0xFF323038;
    private static final int COL_RED = 0xFFA42D38;
    private static final int COL_PARCHMENT = 0xFFD2B7A0;
    private static final int COL_TEXT = 0xFFE7E3DE;
    private static final int COL_MUTED = 0xFF939097;
    private static final int COL_SAGE = 0xFF6F9A78;
    private static final int COL_LOCKED = 0xFF2B2A30;

    private static final int HEADER_H = 28;
    private static final int FOOTER_H = 24;

    private ResourceLocation selectedChapterId;
    @Nullable
    private ResourceLocation selectedQuestId;
    private boolean showChapters = true;
    private boolean showDetails = true;
    private boolean draggingGraph = false;
    private enum StateFilter { ALL, AVAILABLE, UNCLAIMED, COMPLETED }
    private StateFilter stateFilter = StateFilter.ALL;
    private double detailScrollY = 0.0;
    private double detailScrollMax = 0.0;

    private EditBox searchBox;
    private String searchQuery = "";
    private List<QuestDefinition> searchResults = List.of();
    private record PrerequisiteLink(ResourceLocation id, int top, int bottom) {}
    private final List<PrerequisiteLink> prerequisiteLinks = new ArrayList<>();

    // Cached wrapped description lines for selected quest
    @Nullable
    private ResourceLocation cachedDescQuestId;
    private int cachedDescWidth = -1;
    private List<FormattedCharSequence> cachedDescLines = List.of();

    // Computed layout bounds
    private int chaptersW;
    private int detailsW;
    private int graphX;
    private int graphY;
    private int graphW;
    private int graphH;

    public QuestBookScreen() {
        super(Component.translatable("screen.stillwatchingcore.quest_book"));
    }

    @Override
    protected void init() {
        super.init();
        QuestRegistrySnapshot snapshot = ClientQuestCache.getSnapshot();
        if (snapshot.isEmpty()) {
            StillWatchingNetwork.sendToServer(new C2SRequestSnapshotPacket(0));
        }

        if (selectedChapterId == null) {
            selectedChapterId = ClientQuestCache.getLastSelectedChapterId();
        }
        if (selectedChapterId == null && !snapshot.chapters().isEmpty()) {
            selectedChapterId = snapshot.chapters().get(0).id();
        }
        if (selectedQuestId == null) {
            selectedQuestId = ClientQuestCache.getLastSelectedQuestId();
        }

        if (this.width < 560) {
            showChapters = false;
        }
        if (this.width < 440) {
            showDetails = false;
        }

        recomputePanelLayout();

        this.searchBox = new EditBox(this.font, 8, this.height - FOOTER_H + 4, this.width < 430 ? 94 : 132, 16, Component.literal("Search"));
        this.searchBox.setMaxLength(48);
        this.searchBox.setHint(Component.literal("Search quests..."));
        this.searchBox.setValue(searchQuery);
        this.searchBox.setResponder(this::onSearchChanged);
        this.addRenderableWidget(this.searchBox);
    }

    @Override
    public void resize(net.minecraft.client.Minecraft minecraft, int width, int height) {
        String prevSearch = this.searchQuery;
        super.resize(minecraft, width, height);
        this.searchQuery = prevSearch;
        if (this.searchBox != null) {
            this.searchBox.setValue(prevSearch);
        }
        recomputePanelLayout();
    }

    private void recomputePanelLayout() {
        this.chaptersW = showChapters ? Math.min(192, Math.max(146, this.width / 4)) : 0;
        this.detailsW = showDetails ? Math.min(208, Math.max(158, this.width / 3)) : 0;
        this.graphX = chaptersW;
        this.graphY = HEADER_H;
        this.graphW = Math.max(100, this.width - chaptersW - detailsW);
        this.graphH = Math.max(80, this.height - HEADER_H - FOOTER_H);
        if (this.searchBox != null) {
            this.searchBox.setWidth(this.width < 430 ? 94 : 132);
        }
    }

    private void onSearchChanged(String raw) {
        this.searchQuery = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (this.searchQuery.isEmpty()) {
            this.searchResults = List.of();
            return;
        }
        QuestRegistrySnapshot snapshot = ClientQuestCache.getSnapshot();
        List<QuestDefinition> matches = new ArrayList<>();
        for (QuestDefinition q : snapshot.quests()) {
            if (q.title().toLowerCase(Locale.ROOT).contains(this.searchQuery)
                    || q.subtitle().toLowerCase(Locale.ROOT).contains(this.searchQuery)
                    || q.description().toLowerCase(Locale.ROOT).contains(this.searchQuery)) {
                matches.add(q);
                if (matches.size() >= 8) {
                    break;
                }
            }
        }
        this.searchResults = matches;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, COL_BG);

        QuestRegistrySnapshot snapshot = ClientQuestCache.getSnapshot();
        ensureValidSelection(snapshot);

        renderHeader(graphics, snapshot, mouseX, mouseY);
        if (showChapters) {
            renderChapterSidebar(graphics, snapshot, mouseX, mouseY);
        }
        renderQuestGraph(graphics, snapshot, mouseX, mouseY);
        if (showDetails) {
            renderDetailPanel(graphics, snapshot, mouseX, mouseY);
        }
        renderFooter(graphics, mouseX, mouseY);

        super.render(graphics, mouseX, mouseY, partialTick);

        if (!searchQuery.isEmpty() && searchBox != null && searchBox.isFocused()) {
            renderSearchDropdown(graphics, mouseX, mouseY);
        } else if (inRect(mouseX, mouseY, this.width - 70, 5, 18, 18)) {
            graphics.renderTooltip(this.font, Component.literal("Visual Effects & Audio Notice"), mouseX, mouseY);
        } else if (showChapters && mouseX >= 4 && mouseX < chaptersW - 4
                && mouseY >= HEADER_H + 20 && mouseY < this.height - FOOTER_H) {
            int rowStep = chapterRowStep(snapshot);
            int offset = mouseY - (HEADER_H + 20);
            int index = offset / rowStep;
            if (offset % rowStep < rowStep - 3 && index < snapshot.chapters().size()) {
                graphics.renderTooltip(this.font, Component.literal(snapshot.chapters().get(index).title()), mouseX, mouseY);
            }
        } else {
            renderGraphTooltip(graphics, snapshot, mouseX, mouseY);
        }
    }

    private void ensureValidSelection(QuestRegistrySnapshot snapshot) {
        if (snapshot.chapters().isEmpty()) {
            return;
        }
        if (selectedChapterId == null || snapshot.getChapter(selectedChapterId) == null) {
            selectedChapterId = snapshot.chapters().get(0).id();
            ClientQuestCache.setLastSelectedChapterId(selectedChapterId);
        }
        if (selectedQuestId == null || snapshot.getQuest(selectedQuestId) == null) {
            List<QuestDefinition> inCh = snapshot.questsInChapter(selectedChapterId);
            if (!inCh.isEmpty()) {
                selectedQuestId = inCh.get(0).id();
                ClientQuestCache.setLastSelectedQuestId(selectedQuestId);
            }
        }
    }

    private void renderHeader(GuiGraphics graphics, QuestRegistrySnapshot snapshot, int mouseX, int mouseY) {
        graphics.fill(0, 0, this.width, HEADER_H, COL_PANEL);
        graphics.fill(0, HEADER_H - 1, this.width, HEADER_H, COL_BORDER);
        graphics.fill(0, 0, 3, HEADER_H, COL_RED);

        if (this.width >= 470) {
            graphics.drawString(this.font, "STILL WATCHING", 10, 5, COL_TEXT, false);
            graphics.drawString(this.font, "THE SURVIVOR'S ARCHIVE", 10, 16, COL_MUTED, false);
        } else {
            graphics.drawString(this.font, "ARCHIVE", 10, 10, COL_TEXT, false);
        }

        int completed = ClientQuestCache.countCompletedTotal();
        int total = snapshot.quests().size();
        String countText = completed + " / " + total + " COMPLETED";
        int countW = this.font.width(countText);
        int closeX = this.width - 48;
        int noticeX = closeX - 22;

        drawActionButton(graphics, closeX, 5, 42, 18, "Close", mouseX, mouseY, false);
        drawActionButton(graphics, noticeX, 5, 18, 18, "?", mouseX, mouseY, false);

        int rightEdge = noticeX;
        if (ClientQuestCache.hasAnyUnclaimedRewards()) {
            int claimAllX = noticeX - 66;
            drawActionButton(graphics, claimAllX, 5, 62, 18, "Claim All", mouseX, mouseY, true);
            rightEdge = claimAllX;
        }
        int countX = rightEdge - 8 - countW;
        int minCountX = this.width >= 470 ? 150 : 64;
        if (countX >= minCountX) {
            graphics.drawString(this.font, countText, countX, 10, COL_PARCHMENT, false);
        }
    }

    private int chapterRowStep(QuestRegistrySnapshot snapshot) {
        int available = Math.max(48, this.height - FOOTER_H - (HEADER_H + 22));
        int count = Math.max(1, snapshot.chapters().size());
        return Math.min(47, Math.max(38, available / count));
    }

    private void renderChapterSidebar(GuiGraphics graphics, QuestRegistrySnapshot snapshot, int mouseX, int mouseY) {
        graphics.fill(0, HEADER_H, chaptersW, this.height - FOOTER_H, COL_PANEL);
        graphics.fill(chaptersW - 1, HEADER_H, chaptersW, this.height - FOOTER_H, COL_BORDER);
        graphics.drawString(this.font, "CHAPTERS", 8, HEADER_H + 6, COL_MUTED, false);

        int rowStep = chapterRowStep(snapshot);
        int rowH = rowStep - 3;
        int y = HEADER_H + 20;
        for (ChapterDefinition ch : snapshot.chapters()) {
            boolean selected = ch.id().equals(selectedChapterId);
            boolean hovered = mouseX >= 4 && mouseX < chaptersW - 4 && mouseY >= y && mouseY < y + rowH;

            int bg = selected ? COL_RAISED : (hovered ? 0xFF1B1B20 : COL_PANEL);
            graphics.fill(4, y, chaptersW - 4, y + rowH, bg);
            if (selected) {
                graphics.fill(4, y, 6, y + rowH, COL_RED);
            }
            graphics.fill(4, y + rowH - 1, chaptersW - 4, y + rowH, COL_BORDER);

            renderIcon(graphics, ch.icon(), 10, y + 6);

            List<QuestDefinition> chQuests = snapshot.questsInChapter(ch.id());
            int chDone = ClientQuestCache.countCompletedInChapter(ch.id());
            int chTotal = chQuests.size();
            int pct = QuestGraphMath.completionPercentage(chDone, chTotal);

            int titleW = chaptersW - 36;
            List<FormattedCharSequence> titleLines = this.font.split(Component.literal(ch.title()), titleW);
            int maxTitleLines = rowH >= 43 ? Math.min(2, titleLines.size()) : 1;
            int ty = y + 4;
            for (int i = 0; i < maxTitleLines; i++) {
                graphics.drawString(this.font, titleLines.get(i), 30, ty, selected ? COL_PARCHMENT : COL_TEXT, false);
                ty += 10;
            }
            int progY = Math.max(y + 18, ty + 1);
            graphics.drawString(this.font, chDone + "/" + chTotal + " (" + pct + "%)", 30, progY,
                    chDone == chTotal && chTotal > 0 ? COL_SAGE : COL_MUTED, false);

            // Progress bar
            int barW = chaptersW - 38;
            int barY = Math.min(y + rowH - 4, progY + 10);
            graphics.fill(30, barY, 30 + barW, barY + 2, COL_LOCKED);
            int fillW = chTotal > 0 ? (barW * chDone) / chTotal : 0;
            if (fillW > 0) {
                graphics.fill(30, barY, 30 + fillW, barY + 2, chDone == chTotal ? COL_SAGE : COL_RED);
            }

            y += rowStep;
        }
    }

    private void renderQuestGraph(GuiGraphics graphics, QuestRegistrySnapshot snapshot, int mouseX, int mouseY) {
        graphics.fill(graphX, graphY, graphX + graphW, graphY + graphH, COL_BG);
        if (selectedChapterId == null) {
            return;
        }

        ChapterDefinition chapter = snapshot.getChapter(selectedChapterId);
        List<QuestDefinition> quests = snapshot.questsInChapter(selectedChapterId);
        if (quests.isEmpty()) {
            graphics.drawCenteredString(this.font, "No quest entries loaded.", graphX + graphW / 2, graphY + graphH / 2, COL_MUTED);
            return;
        }

        ClientQuestCache.ViewportState vp = ClientQuestCache.getOrCreateViewport(selectedChapterId);
        int centerX = graphX + graphW / 2;
        int centerY = graphY + graphH / 2;

        graphics.enableScissor(graphX, graphY, graphX + graphW, graphY + graphH);

        // Subtle grid dots for spatial orientation
        renderSubtleGrid(graphics, centerX, centerY, vp);

        // Optional low-alpha chapter motif sized to frame the graph canvas
        if (chapter != null && chapter.motifTexture() != null) {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 0.14f);
            int mW = Math.max((int) (graphW * 0.78), (int) Math.round(420 * vp.zoom));
            int mH = mW / 2;
            int mX = (int) Math.round(centerX + vp.panX * vp.zoom - mW * 0.5);
            int mY = (int) Math.round(centerY + (14 + vp.panY) * vp.zoom - mH * 0.5);
            graphics.blit(chapter.motifTexture(), mX, mY, 0, 0, mW, mH, mW, mH);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        }

        // 1. Dependency lines
        for (QuestDefinition q : quests) {
            if (!matchesFilter(q)) continue;
            double x2 = QuestGraphMath.worldToScreenX(q.layout().x(), centerX, vp.panX, vp.zoom);
            double y2 = QuestGraphMath.worldToScreenY(q.layout().y(), centerY, vp.panY, vp.zoom);
            for (ResourceLocation depId : q.dependencies()) {
                QuestDefinition dep = snapshot.getQuest(depId);
                if (dep == null || !dep.chapterId().equals(selectedChapterId) || !matchesFilter(dep)) {
                    continue;
                }
                double x1 = QuestGraphMath.worldToScreenX(dep.layout().x(), centerX, vp.panX, vp.zoom);
                double y1 = QuestGraphMath.worldToScreenY(dep.layout().y(), centerY, vp.panY, vp.zoom);
                boolean depDone = ClientQuestCache.getQuestState(dep).isCompletedOrClaimed();
                boolean focusEdge = q.id().equals(selectedQuestId) || dep.id().equals(selectedQuestId);
                int lineColor = focusEdge ? 0xF0E6C896 : (depDone ? 0xE67FB588 : 0xD08B8196);
                drawDependencyLine(graphics, (int) Math.round(x1), (int) Math.round(y1),
                        (int) Math.round(x2), (int) Math.round(y2), lineColor, depDone || focusEdge);
            }
        }

        // 2. Quest nodes (with off-screen culling)
        PlayerQuestData data = ClientQuestCache.getPlayerData();
        for (QuestDefinition q : quests) {
            if (!matchesFilter(q)) continue;
            double sx = QuestGraphMath.worldToScreenX(q.layout().x(), centerX, vp.panX, vp.zoom);
            double sy = QuestGraphMath.worldToScreenY(q.layout().y(), centerY, vp.panY, vp.zoom);
            int radius = QuestGraphMath.nodePixelRadius(q.layout().size(), vp.zoom);

            if (!QuestGraphMath.isNodeVisible(sx, sy, radius + 4, graphX, graphY, graphX + graphW, graphY + graphH)) {
                continue;
            }

            QuestState state = ClientQuestCache.getQuestState(q);
            boolean selected = q.id().equals(selectedQuestId);
            boolean hovered = QuestGraphMath.isPointInsideNode(mouseX, mouseY, sx, sy, radius);
            boolean unclaimed = QuestProgressionEngine.hasUnclaimedRewards(q, data.getRecord(q.id()));

            drawQuestNode(graphics, q, state, (int) Math.round(sx), (int) Math.round(sy), radius, selected, hovered, unclaimed);
        }

        graphics.disableScissor();
        drawActionButton(graphics, graphX + 6, graphY + 6, 94, 18,
                "Show: " + switch (stateFilter) {
                    case ALL -> "All";
                    case AVAILABLE -> "Active";
                    case UNCLAIMED -> "Unclaimed";
                    case COMPLETED -> "Complete";
                }, mouseX, mouseY, false);
    }

    private boolean matchesFilter(QuestDefinition quest) {
        QuestState state = ClientQuestCache.getQuestState(quest);
        return switch (stateFilter) {
            case ALL -> true;
            case AVAILABLE -> state == QuestState.AVAILABLE || state == QuestState.IN_PROGRESS;
            case UNCLAIMED -> QuestProgressionEngine.hasUnclaimedRewards(quest,
                    ClientQuestCache.getPlayerData().getRecord(quest.id()));
            case COMPLETED -> state.isCompletedOrClaimed();
        };
    }

    private void renderSubtleGrid(GuiGraphics graphics, int centerX, int centerY, ClientQuestCache.ViewportState vp) {
        int step = Math.max(16, (int) Math.round(QuestGraphMath.BASE_GRID_PIXELS * vp.zoom));
        int offsetX = Math.floorMod((int) Math.round(centerX + vp.panX * vp.zoom), step);
        int offsetY = Math.floorMod((int) Math.round(centerY + vp.panY * vp.zoom), step);
        for (int gx = graphX + offsetX; gx < graphX + graphW; gx += step) {
            for (int gy = graphY + offsetY; gy < graphY + graphH; gy += step) {
                graphics.fill(gx, gy, gx + 1, gy + 1, 0xFF19191E);
            }
        }
    }

    private void drawDependencyLine(GuiGraphics graphics, int x1, int y1, int x2, int y2, int color, boolean solid) {
        int steps = Math.max(1, Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)) / 2);
        for (int i = 0; i <= steps; i++) {
            if (!solid && (i % 4 == 3)) {
                continue;
            }
            float t = (float) i / (float) steps;
            int px = Math.round(x1 + (x2 - x1) * t);
            int py = Math.round(y1 + (y2 - y1) * t);
            graphics.fill(px - 1, py - 1, px + 1, py + 1, color);
        }
        // Subtle directional marker biased toward the dependent quest
        int mx = Math.round(x1 + (x2 - x1) * 0.65f);
        int my = Math.round(y1 + (y2 - y1) * 0.65f);
        graphics.fill(mx - 2, my - 2, mx + 2, my + 2, color);
    }

    private void drawQuestNode(
            GuiGraphics graphics,
            QuestDefinition q,
            QuestState state,
            int cx,
            int cy,
            int r,
            boolean selected,
            boolean hovered,
            boolean unclaimed
    ) {
        int fill = switch (state) {
            case LOCKED -> 0xFF131317;
            case AVAILABLE -> 0xFF1E1E24;
            case IN_PROGRESS -> 0xFF281D20;
            case COMPLETED -> 0xFF1C2820;
            case CLAIMED -> 0xFF162119;
        };
        int border = switch (state) {
            case LOCKED -> 0xFF34323A;
            case AVAILABLE -> COL_PARCHMENT;
            case IN_PROGRESS -> COL_RED;
            case COMPLETED, CLAIMED -> COL_SAGE;
        };
        if (selected) {
            border = 0xFFFFFFFF;
        } else if (hovered) {
            border = COL_PARCHMENT;
        }

        QuestNodeStyle style = q.layout().style();
        int left = cx - r;
        int top = cy - r;
        int right = cx + r;
        int bottom = cy + r;

        if (style == QuestNodeStyle.MILESTONE) {
            // Chamfered diamond-accented frame
            graphics.fill(left + 2, top, right - 2, bottom, fill);
            graphics.fill(left, top + 2, right, bottom - 2, fill);
            graphics.fill(left + 2, top, right - 2, top + 1, border);
            graphics.fill(left + 2, bottom - 1, right - 2, bottom, border);
            graphics.fill(left, top + 2, left + 1, bottom - 2, border);
            graphics.fill(right - 1, top + 2, right, bottom - 2, border);
        } else if (style == QuestNodeStyle.BOSS || style == QuestNodeStyle.FINALE) {
            graphics.fill(left, top, right, bottom, fill);
            drawRectBorder(graphics, left, top, right, bottom, border);
            drawRectBorder(graphics, left - 2, top - 2, right + 2, bottom + 2, state == QuestState.LOCKED ? 0xFF34323A : COL_RED);
        } else if (style == QuestNodeStyle.OPTIONAL || q.optional()) {
            graphics.fill(left + 1, top + 1, right - 1, bottom - 1, fill);
            drawRectBorder(graphics, left + 1, top + 1, right - 1, bottom - 1, state == QuestState.LOCKED ? 0xFF565260 : border);
            // Corner brackets + top-left hollow pip distinguish optional quests from mandatory routes
            graphics.fill(left - 1, top - 1, left + 3, top, border);
            graphics.fill(left - 1, top - 1, left, top + 3, border);
            graphics.fill(right - 3, bottom, right + 1, bottom + 1, border);
            graphics.fill(right, bottom - 3, right + 1, bottom + 1, border);
            graphics.fill(left + 1, top + 1, left + 4, top + 4, COL_PARCHMENT);
        } else {
            graphics.fill(left, top, right, bottom, fill);
            drawRectBorder(graphics, left, top, right, bottom, border);
        }

        if (q.hidden() && state == QuestState.LOCKED) {
            graphics.drawCenteredString(this.font, "?", cx, cy - 4, COL_MUTED);
        } else {
            renderIcon(graphics, q.icon(), cx - 8, cy - 8);
        }

        // Explicit non-color state indicator badges
        if (unclaimed) {
            graphics.fill(right - 6, top - 2, right + 2, top + 6, COL_RED);
            graphics.drawString(this.font, "!", right - 3, top - 1, COL_TEXT, false);
        } else if (state.isCompletedOrClaimed()) {
            graphics.fill(right - 6, bottom - 6, right + 1, bottom + 1, COL_SAGE);
        } else if (state == QuestState.LOCKED) {
            graphics.fill(left, top, left + 4, top + 4, 0xFF55525C);
        }
    }

    private void renderDetailPanel(GuiGraphics graphics, QuestRegistrySnapshot snapshot, int mouseX, int mouseY) {
        prerequisiteLinks.clear();
        int px = this.width - detailsW;
        graphics.fill(px, HEADER_H, this.width, this.height - FOOTER_H, COL_PANEL);
        graphics.fill(px, HEADER_H, px + 1, this.height - FOOTER_H, COL_BORDER);

        QuestDefinition quest = selectedQuestId != null ? snapshot.getQuest(selectedQuestId) : null;
        if (quest == null) {
            graphics.drawString(this.font, "Select a dossier node.", px + 10, HEADER_H + 14, COL_MUTED, false);
            return;
        }

        QuestState state = ClientQuestCache.getQuestState(quest);
        QuestProgressRecord rec = ClientQuestCache.getPlayerData().getRecord(quest.id());
        int innerW = detailsW - 18;
        int y = HEADER_H + 8;

        // Title & icon (wrap up to 2 lines so long titles never truncate silently)
        renderIcon(graphics, quest.icon(), px + 8, y);
        List<FormattedCharSequence> titleLines = this.font.split(Component.literal(quest.title()), Math.max(40, innerW - 22));
        int titleLineCount = Math.min(2, titleLines.size());
        for (int i = 0; i < titleLineCount; i++) {
            graphics.drawString(this.font, titleLines.get(i), px + 28, y + i * 10, COL_TEXT, false);
        }
        String statusText = switch (state) {
            case LOCKED -> "LOCKED";
            case AVAILABLE -> "AVAILABLE";
            case IN_PROGRESS -> "IN PROGRESS";
            case COMPLETED -> QuestProgressionEngine.hasUnclaimedRewards(quest, rec) ? "UNCLAIMED" : "COMPLETED";
            case CLAIMED -> "CLAIMED";
        };
        if (quest.optional() || quest.layout().style() == QuestNodeStyle.OPTIONAL) {
            statusText = statusText + " • OPTIONAL";
        }
        int statusColor = switch (state) {
            case LOCKED -> COL_MUTED;
            case AVAILABLE -> COL_PARCHMENT;
            case IN_PROGRESS -> COL_RED;
            case COMPLETED, CLAIMED -> COL_SAGE;
        };
        int statusY = y + Math.max(12, titleLineCount * 10 + 1);
        graphics.drawString(this.font, this.font.plainSubstrByWidth(statusText, Math.max(40, innerW - 22)),
                px + 28, statusY, statusColor, false);
        y = statusY + 13;

        if (!quest.subtitle().isBlank()) {
            List<FormattedCharSequence> subLines = this.font.split(Component.literal(quest.subtitle()), innerW);
            int maxSubLines = Math.min(2, subLines.size());
            for (int i = 0; i < maxSubLines; i++) {
                graphics.drawString(this.font, subLines.get(i), px + 8, y, COL_PARCHMENT, false);
                y += 10;
            }
            y += 2;
        }

        // Scrollable content area
        int contentTop = y + 2;
        int contentBottom = this.height - FOOTER_H - 42;
        graphics.enableScissor(px + 4, contentTop, this.width - 4, contentBottom);

        int curY = contentTop - (int) detailScrollY;

        // Description
        if (!quest.id().equals(cachedDescQuestId) || cachedDescWidth != innerW) {
            cachedDescQuestId = quest.id();
            cachedDescWidth = innerW;
            cachedDescLines = this.font.split(Component.literal(quest.description()), innerW);
        }
        for (FormattedCharSequence line : cachedDescLines) {
            graphics.drawString(this.font, line, px + 8, curY, COL_TEXT, false);
            curY += 10;
        }
        curY += 6;

        // Lock explanation
        if (state == QuestState.LOCKED && !quest.dependencies().isEmpty()) {
            graphics.drawString(this.font, "REQUIRES:", px + 8, curY, COL_RED, false);
            curY += 11;
            for (ResourceLocation depId : quest.dependencies()) {
                QuestDefinition dep = snapshot.getQuest(depId);
                String depName = dep != null ? dep.title() : depId.getPath();
                boolean depDone = dep != null && ClientQuestCache.getQuestState(dep).isCompletedOrClaimed();
                String prefix = depDone ? "[OK] " : "[--] ";
                graphics.drawString(this.font, this.font.plainSubstrByWidth(prefix + depName, innerW),
                        px + 8, curY, depDone ? COL_SAGE : COL_MUTED, false);
                if (dep != null && curY + 10 > contentTop && curY < contentBottom) {
                    prerequisiteLinks.add(new PrerequisiteLink(depId, Math.max(contentTop, curY),
                            Math.min(contentBottom, curY + 10)));
                }
                curY += 10;
            }
            curY += 6;
        }

        // Objectives
        graphics.drawString(this.font, "OBJECTIVES", px + 8, curY, COL_MUTED, false);
        curY += 11;
        for (ObjectiveDefinition obj : quest.objectives()) {
            long cur = rec != null ? rec.getObjectiveProgress(obj.id()) : 0L;
            String label = obj.label().isBlank() ? obj.id() : obj.label();
            String prog = cur + "/" + obj.target();
            int progW = this.font.width(prog);
            int labelWidth = Math.max(1, innerW - progW - 6);
            boolean done = cur >= obj.target();
            List<FormattedCharSequence> objectiveLines = this.font.split(Component.literal(label), labelWidth);
            graphics.drawString(this.font, prog, px + detailsW - 10 - progW, curY, done ? COL_SAGE : COL_PARCHMENT, false);
            for (FormattedCharSequence line : objectiveLines) {
                graphics.drawString(this.font, line, px + 8, curY, done ? COL_SAGE : COL_TEXT, false);
                curY += 10;
            }
            graphics.fill(px + 8, curY, px + detailsW - 10, curY + 2, COL_LOCKED);
            int fillW = (int) ((innerW) * Math.min(1.0, (double) cur / (double) Math.max(1L, obj.target())));
            if (fillW > 0) {
                graphics.fill(px + 8, curY, px + 8 + fillW, curY + 2, done ? COL_SAGE : COL_RED);
            }
            curY += 6;
        }

        // Rewards
        if (!quest.rewards().isEmpty()) {
            curY += 4;
            graphics.drawString(this.font, "REWARDS", px + 8, curY, COL_MUTED, false);
            curY += 11;
            for (RewardDefinition reward : quest.rewards()) {
                boolean claimed = rec != null && rec.isRewardClaimed(reward.id());
                if (RewardType.ITEM.equals(reward.type()) && reward.itemId() != null) {
                    Item item = ForgeRegistries.ITEMS.getValue(reward.itemId());
                    ItemStack stack = new ItemStack(item != null ? item : Items.BARRIER, reward.count());
                    graphics.renderItem(stack, px + 8, curY);
                    String rawName = stack.getHoverName().getString() + " x" + reward.count() + (claimed ? " [Claimed]" : "");
                    List<FormattedCharSequence> rewardLines = this.font.split(Component.literal(rawName), Math.max(36, innerW - 22));
                    int shownRewardLines = Math.min(2, rewardLines.size());
                    for (int rl = 0; rl < shownRewardLines; rl++) {
                        graphics.drawString(this.font, rewardLines.get(rl), px + 28, curY + 2 + rl * 9, claimed ? COL_SAGE : COL_TEXT, false);
                    }
                    curY += Math.max(18, shownRewardLines * 9 + 4);
                } else {
                    String xpText = (RewardType.XP_POINTS.equals(reward.type())
                            ? reward.amount() + " XP"
                            : reward.amount() + " XP Levels") + (claimed ? " [Claimed]" : "");
                    graphics.drawString(this.font, xpText, px + 8, curY + 2, claimed ? COL_SAGE : COL_PARCHMENT, false);
                    curY += 14;
                }
            }
        }

        graphics.disableScissor();
        detailScrollMax = Math.max(0, curY + detailScrollY - contentBottom);
        detailScrollY = Math.min(detailScrollY, detailScrollMax);

        // Action buttons at bottom of detail panel
        int btnY = this.height - FOOTER_H - 24;
        int btnW = (innerW - 4) / 2;
        boolean isTracked = quest.id().equals(ClientQuestCache.getPlayerData().getTrackedQuestId());
        drawActionButton(graphics, px + 8, btnY, btnW, 18, isTracked ? "Untrack" : "Track", mouseX, mouseY, false);

        boolean canClaim = QuestProgressionEngine.hasUnclaimedRewards(quest, rec);
        drawActionButton(graphics, px + 12 + btnW, btnY, btnW, 18,
                canClaim ? "Claim" : switch (state) {
                    case LOCKED -> "Locked";
                    case AVAILABLE, IN_PROGRESS -> "Incomplete";
                    case COMPLETED -> "Completed";
                    case CLAIMED -> "Claimed";
                },
                mouseX, mouseY, canClaim);

        String feedback = ClientQuestCache.getActiveFeedback();
        if (feedback != null) {
            graphics.drawString(this.font, this.font.plainSubstrByWidth(feedback, innerW),
                    px + 8, btnY - 12, COL_PARCHMENT, false);
        }
    }

    private void renderFooter(GuiGraphics graphics, int mouseX, int mouseY) {
        int fy = this.height - FOOTER_H;
        graphics.fill(0, fy, this.width, this.height, COL_PANEL);
        graphics.fill(0, fy, this.width, fy + 1, COL_BORDER);

        int toggleStartX = (this.width < 430 ? 106 : 146);
        drawActionButton(graphics, toggleStartX, fy + 3, 56, 18, showChapters ? "Chapters-" : "Chapters+", mouseX, mouseY, false);
        drawActionButton(graphics, toggleStartX + 60, fy + 3, 52, 18, showDetails ? "Details-" : "Details+", mouseX, mouseY, false);

        int zoomRight = this.width - detailsW - 8;
        if (zoomRight < toggleStartX + 236) {
            zoomRight = this.width - 8;
        }
        double zoom = selectedChapterId != null ? ClientQuestCache.getOrCreateViewport(selectedChapterId).zoom : 1.0;
        String zoomLabel = Math.round(zoom * 100) + "%";
        drawActionButton(graphics, zoomRight - 46, fy + 3, 46, 18, "Fit", mouseX, mouseY, false);
        drawActionButton(graphics, zoomRight - 68, fy + 3, 18, 18, "+", mouseX, mouseY, false);
        graphics.drawCenteredString(this.font, zoomLabel, zoomRight - 88, fy + 8, COL_MUTED);
        drawActionButton(graphics, zoomRight - 122, fy + 3, 18, 18, "-", mouseX, mouseY, false);
    }

    private void renderSearchDropdown(GuiGraphics graphics, int mouseX, int mouseY) {
        int dropH = Math.max(1, searchResults.size()) * 14 + 4;
        int dropY = this.height - FOOTER_H - dropH - 2;
        graphics.fill(8, dropY, 196, dropY + dropH, COL_RAISED);
        drawRectBorder(graphics, 8, dropY, 196, dropY + dropH, COL_PARCHMENT);
        int y = dropY + 2;
        if (searchResults.isEmpty()) {
            graphics.drawString(this.font, "No matching quests", 12, y + 3, COL_MUTED, false);
        }
        for (QuestDefinition q : searchResults) {
            boolean hovered = mouseX >= 8 && mouseX <= 196 && mouseY >= y && mouseY < y + 14;
            if (hovered) {
                graphics.fill(9, y, 195, y + 14, COL_RED);
            }
            graphics.drawString(this.font, this.font.plainSubstrByWidth(q.title(), 180), 12, y + 3, COL_TEXT, false);
            y += 14;
        }
    }

    private void renderGraphTooltip(GuiGraphics graphics, QuestRegistrySnapshot snapshot, int mouseX, int mouseY) {
        if (selectedChapterId == null || mouseX < graphX || mouseX > graphX + graphW || mouseY < graphY || mouseY > graphY + graphH) {
            return;
        }
        QuestDefinition hovered = findHoveredQuest(snapshot, mouseX, mouseY);
        if (hovered == null) {
            return;
        }
        QuestState state = ClientQuestCache.getQuestState(hovered);
        String title = hovered.hidden() && state == QuestState.LOCKED ? "???" : hovered.title();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(title));
        if (!hovered.subtitle().isBlank() && !(hovered.hidden() && state == QuestState.LOCKED)) {
            lines.add(Component.literal(hovered.subtitle()).withStyle(s -> s.withColor(0x939097)));
        }
        String roleTag = (hovered.optional() || hovered.layout().style() == QuestNodeStyle.OPTIONAL) ? " (Optional)" : "";
        lines.add(Component.literal("Status: " + state.name() + roleTag).withStyle(s -> s.withColor(0xD2B7A0)));
        graphics.renderComponentTooltip(this.font, lines, mouseX, mouseY);
    }

    @Nullable
    private QuestDefinition findHoveredQuest(QuestRegistrySnapshot snapshot, double mouseX, double mouseY) {
        if (selectedChapterId == null) {
            return null;
        }
        ClientQuestCache.ViewportState vp = ClientQuestCache.getOrCreateViewport(selectedChapterId);
        int centerX = graphX + graphW / 2;
        int centerY = graphY + graphH / 2;
        List<QuestDefinition> quests = snapshot.questsInChapter(selectedChapterId);
        for (int i = quests.size() - 1; i >= 0; i--) {
            QuestDefinition q = quests.get(i);
            if (!matchesFilter(q)) continue;
            double sx = QuestGraphMath.worldToScreenX(q.layout().x(), centerX, vp.panX, vp.zoom);
            double sy = QuestGraphMath.worldToScreenY(q.layout().y(), centerY, vp.panY, vp.zoom);
            int r = QuestGraphMath.nodePixelRadius(q.layout().size(), vp.zoom);
            if (QuestGraphMath.isPointInsideNode(mouseX, mouseY, sx, sy, r)) {
                return q;
            }
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        QuestRegistrySnapshot snapshot = ClientQuestCache.getSnapshot();

        // Search dropdown click
        if (!searchResults.isEmpty() && searchBox != null && searchBox.isFocused()) {
            int dropH = searchResults.size() * 14 + 4;
            int dropY = this.height - FOOTER_H - dropH - 2;
            if (mouseX >= 8 && mouseX <= 196 && mouseY >= dropY && mouseY <= dropY + dropH) {
                int idx = (int) ((mouseY - dropY - 2) / 14);
                if (idx >= 0 && idx < searchResults.size()) {
                    jumpToQuest(searchResults.get(idx));
                    searchBox.setFocused(false);
                    return true;
                }
            }
        }

        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        // Header buttons
        int closeX = this.width - 48;
        int noticeX = closeX - 22;
        if (inRect(mouseX, mouseY, closeX, 5, 42, 18)) {
            this.onClose();
            return true;
        }
        if (inRect(mouseX, mouseY, noticeX, 5, 18, 18)) {
            if (this.minecraft != null) {
                this.minecraft.setScreen(new VisualEffectsNoticeScreen(this));
            }
            return true;
        }
        if (ClientQuestCache.hasAnyUnclaimedRewards() && inRect(mouseX, mouseY, noticeX - 66, 5, 62, 18)) {
            StillWatchingNetwork.sendToServer(new C2SClaimRewardPacket(true, null, ""));
            return true;
        }

        // Footer buttons
        int fy = this.height - FOOTER_H;
        int toggleStartX = (this.width < 430 ? 106 : 146);
        if (inRect(mouseX, mouseY, toggleStartX, fy + 3, 56, 18)) {
            showChapters = !showChapters;
            recomputePanelLayout();
            return true;
        }
        if (inRect(mouseX, mouseY, toggleStartX + 60, fy + 3, 52, 18)) {
            showDetails = !showDetails;
            recomputePanelLayout();
            return true;
        }
        int zoomRight = this.width - detailsW - 8;
        if (zoomRight < toggleStartX + 236) {
            zoomRight = this.width - 8;
        }
        if (selectedChapterId != null) {
            if (inRect(mouseX, mouseY, zoomRight - 46, fy + 3, 46, 18)) {
                fitChapter(snapshot);
                playInterfaceClick();
                return true;
            }
            if (inRect(mouseX, mouseY, zoomRight - 68, fy + 3, 18, 18)) {
                adjustZoom(0.15);
                return true;
            }
            if (inRect(mouseX, mouseY, zoomRight - 122, fy + 3, 18, 18)) {
                adjustZoom(-0.15);
                return true;
            }
        }

        // Chapter sidebar clicks
        if (showChapters && mouseX < chaptersW && mouseY >= HEADER_H + 20 && mouseY < fy) {
            int rowStep = chapterRowStep(snapshot);
            int idx = (int) ((mouseY - (HEADER_H + 20)) / rowStep);
            if (idx >= 0 && idx < snapshot.chapters().size()) {
                selectChapter(snapshot, snapshot.chapters().get(idx).id());
                playInterfaceClick();
                return true;
            }
        }

        // Detail panel buttons
        if (showDetails && mouseX >= this.width - detailsW && selectedQuestId != null) {
            int px = this.width - detailsW;
            if (button == 0 && mouseX >= px + 8 && mouseX < this.width - 8) {
                for (PrerequisiteLink link : prerequisiteLinks) {
                    if (mouseY >= link.top() && mouseY < link.bottom()) {
                        QuestDefinition prerequisite = snapshot.getQuest(link.id());
                        if (prerequisite != null) {
                            jumpToQuest(prerequisite);
                            prerequisiteLinks.clear();
                            return true;
                        }
                    }
                }
            }
            int innerW = detailsW - 18;
            int btnY = this.height - FOOTER_H - 24;
            int btnW = (innerW - 4) / 2;
            if (inRect(mouseX, mouseY, px + 8, btnY, btnW, 18)) {
                boolean currentlyTracked = selectedQuestId.equals(ClientQuestCache.getPlayerData().getTrackedQuestId());
                StillWatchingNetwork.sendToServer(new C2SSetTrackedQuestPacket(currentlyTracked ? null : selectedQuestId));
                return true;
            }
            if (inRect(mouseX, mouseY, px + 12 + btnW, btnY, btnW, 18)) {
                QuestDefinition q = snapshot.getQuest(selectedQuestId);
                if (q != null && QuestProgressionEngine.hasUnclaimedRewards(q, ClientQuestCache.getPlayerData().getRecord(q.id()))) {
                    StillWatchingNetwork.sendToServer(new C2SClaimRewardPacket(false, q.id(), ""));
                }
                return true;
            }
        }

        if (button == 0 && selectedChapterId != null
                && inRect(mouseX, mouseY, graphX + 6, graphY + 6, 94, 18)) {
            StateFilter[] filters = StateFilter.values();
            stateFilter = filters[(stateFilter.ordinal() + 1) % filters.length];
            playInterfaceClick();
            return true;
        }

        // Graph node selection or pan start
        if (mouseX >= graphX && mouseX <= graphX + graphW && mouseY >= graphY && mouseY <= graphY + graphH) {
            QuestDefinition hit = findHoveredQuest(snapshot, mouseX, mouseY);
            if (hit != null) {
                selectedQuestId = hit.id();
                ClientQuestCache.setLastSelectedQuestId(hit.id());
                detailScrollY = 0.0;
                return true;
            }
            if (button == 0) {
                draggingGraph = true;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 70 && hasControlDown() && searchBox != null) {
            setFocused(searchBox);
            searchBox.setFocused(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        draggingGraph = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingGraph && selectedChapterId != null) {
            ClientQuestCache.ViewportState vp = ClientQuestCache.getOrCreateViewport(selectedChapterId);
            double nextPanX = vp.panX + dragX / vp.zoom;
            double nextPanY = vp.panY + dragY / vp.zoom;
            ClientQuestCache.setViewport(selectedChapterId, nextPanX, nextPanY, vp.zoom);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (showDetails && mouseX >= this.width - detailsW) {
            detailScrollY = Math.max(0.0, Math.min(detailScrollMax, detailScrollY - delta * 14.0));
            return true;
        }
        if (mouseX >= graphX && mouseX <= graphX + graphW && mouseY >= graphY && mouseY <= graphY + graphH) {
            adjustZoomAt(delta * 0.12, mouseX, mouseY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private void adjustZoom(double delta) {
        adjustZoomAt(delta, graphX + graphW / 2.0, graphY + graphH / 2.0);
    }

    private void playInterfaceClick() {
        if (StillWatchingConfig.interfaceSoundsEnabled) {
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f, 0.35f));
        }
    }

    private void fitChapter(QuestRegistrySnapshot snapshot) {
        List<QuestDefinition> quests = snapshot.questsInChapter(selectedChapterId);
        if (quests.isEmpty()) {
            return;
        }
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        for (QuestDefinition quest : quests) {
            // Include the scaled node radius; an additional screen-space margin covers
            // the renderer's minimum radius and selection outline at small zoom levels.
            double radius = QuestGraphMath.BASE_NODE_PIXELS * quest.layout().size()
                    / (2.0 * QuestGraphMath.BASE_GRID_PIXELS);
            minX = Math.min(minX, quest.layout().x() - radius);
            maxX = Math.max(maxX, quest.layout().x() + radius);
            minY = Math.min(minY, quest.layout().y() - radius);
            maxY = Math.max(maxY, quest.layout().y() + radius);
        }
        double zoom = QuestGraphMath.fitZoom(minX, minY, maxX, maxY, graphW, graphH, 20);
        ClientQuestCache.setViewport(selectedChapterId,
                -(minX + maxX) * 0.5 * QuestGraphMath.BASE_GRID_PIXELS,
                -(minY + maxY) * 0.5 * QuestGraphMath.BASE_GRID_PIXELS, zoom);
    }

    private void adjustZoomAt(double delta, double mouseX, double mouseY) {
        if (selectedChapterId == null) {
            return;
        }
        ClientQuestCache.ViewportState vp = ClientQuestCache.getOrCreateViewport(selectedChapterId);
        double nextZoom = QuestGraphMath.clampZoom(vp.zoom + delta);
        double centerX = graphX + graphW / 2;
        double centerY = graphY + graphH / 2;
        double panX = vp.panX + (mouseX - centerX) * (1.0 / nextZoom - 1.0 / vp.zoom);
        double panY = vp.panY + (mouseY - centerY) * (1.0 / nextZoom - 1.0 / vp.zoom);
        ClientQuestCache.setViewport(selectedChapterId, panX, panY, nextZoom);
    }

    private void selectChapter(QuestRegistrySnapshot snapshot, ResourceLocation chapterId) {
        this.selectedChapterId = chapterId;
        ClientQuestCache.setLastSelectedChapterId(chapterId);
        if (!StillWatchingConfig.rememberViewportPerChapter) {
            ClientQuestCache.resetViewport(chapterId);
        }
        List<QuestDefinition> quests = snapshot.questsInChapter(chapterId);
        if (!quests.isEmpty()) {
            this.selectedQuestId = quests.get(0).id();
            ClientQuestCache.setLastSelectedQuestId(this.selectedQuestId);
            this.detailScrollY = 0.0;
        }
    }

    private void jumpToQuest(QuestDefinition quest) {
        stateFilter = StateFilter.ALL;
        this.selectedChapterId = quest.chapterId();
        this.selectedQuestId = quest.id();
        this.detailScrollY = 0.0;
        ClientQuestCache.setLastSelectedChapterId(quest.chapterId());
        ClientQuestCache.setLastSelectedQuestId(quest.id());
        ClientQuestCache.ViewportState vp = ClientQuestCache.getOrCreateViewport(quest.chapterId());
        ClientQuestCache.setViewport(
                quest.chapterId(),
                -quest.layout().x() * QuestGraphMath.BASE_GRID_PIXELS,
                -quest.layout().y() * QuestGraphMath.BASE_GRID_PIXELS,
                vp.zoom
        );
    }

    private void renderIcon(GuiGraphics graphics, QuestIcon icon, int x, int y) {
        if (icon.kind() == QuestIcon.Kind.TEXTURE) {
            graphics.blit(icon.id(), x, y, 0, 0, 16, 16, 16, 16);
        } else {
            Item item = ForgeRegistries.ITEMS.getValue(icon.id());
            graphics.renderItem(new ItemStack(item != null ? item : Items.BOOK, icon.count()), x, y);
        }
    }

    private void drawActionButton(GuiGraphics graphics, int x, int y, int w, int h, String label, int mouseX, int mouseY, boolean accent) {
        boolean hovered = inRect(mouseX, mouseY, x, y, w, h);
        int bg = accent ? (hovered ? 0xFFBC3945 : COL_RED) : (hovered ? 0xFF2B2B32 : COL_RAISED);
        graphics.fill(x, y, x + w, y + h, bg);
        drawRectBorder(graphics, x, y, x + w, y + h, accent ? COL_PARCHMENT : COL_BORDER);
        graphics.drawCenteredString(this.font, label, x + w / 2, y + (h - 8) / 2, COL_TEXT);
    }

    private static void drawRectBorder(GuiGraphics graphics, int left, int top, int right, int bottom, int color) {
        graphics.fill(left, top, right, top + 1, color);
        graphics.fill(left, bottom - 1, right, bottom, color);
        graphics.fill(left, top, left + 1, bottom, color);
        graphics.fill(right - 1, top, right, bottom, color);
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
