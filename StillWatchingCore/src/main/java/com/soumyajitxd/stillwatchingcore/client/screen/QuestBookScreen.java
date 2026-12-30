/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client.screen;

import com.soumyajitxd.stillwatchingcore.client.ObjectiveText;

import com.mojang.math.Axis;
import com.soumyajitxd.stillwatchingcore.client.ClientQuestCache;
import com.soumyajitxd.stillwatchingcore.client.ClientBootstrap;
import com.soumyajitxd.stillwatchingcore.client.render.ArchiveGraphCache;
import com.soumyajitxd.stillwatchingcore.client.render.QuestGraphMath;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.diagnostics.OverwatchDiagnostics;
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
import net.minecraft.locale.Language;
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
import java.util.HashMap;
import java.util.Map;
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
    private static final int GRAPH_TOOLS_H = 28;
    private static final int CHAPTER_LIST_TOP = HEADER_H + 20;
    private static final int BOARD_TEXTURE_WIDTH = 256;
    private static final int BOARD_TEXTURE_HEIGHT = 144;

    private ResourceLocation selectedChapterId;
    @Nullable
    private ResourceLocation selectedQuestId;
    private boolean showChapters = true;
    private boolean showDetails = true;
    private boolean draggingGraph = false;
    private boolean panelDefaultsSet;
    private boolean fitViewport;
    private ResourceLocation fittedOrVisitedChapter;
    private QuestRegistrySnapshot fittedSnapshot;
    private int chapterScroll;
    private enum StateFilter { ALL, AVAILABLE, UNCLAIMED, COMPLETED }
    private StateFilter stateFilter = StateFilter.ALL;
    private final ArchiveGraphCache archiveCache = new ArchiveGraphCache();
    private double detailScrollY = 0.0;
    private double detailScrollMax = 0.0;

    private EditBox searchBox;
    private String searchQuery = "";
    private List<QuestDefinition> searchResults = List.of();
    private QuestRegistrySnapshot searchSnapshot;
    private record PrerequisiteLink(ResourceLocation id, int top, int bottom) {}
    private final List<PrerequisiteLink> prerequisiteLinks = new ArrayList<>();

    // Bounded per-screen wrapping caches. The language/font reload counter invalidates measured text.
    private QuestRegistrySnapshot textSnapshot;
    private long textRevision = -1L;
    private Language textLanguage;
    private int cachedChapterWidth = -1;
    private final Map<ResourceLocation, List<FormattedCharSequence>> wrappedChapterTitles = new HashMap<>();
    private QuestDefinition cachedDetailQuest;
    private int cachedDetailWidth = -1;
    private List<FormattedCharSequence> cachedTitleLines = List.of();
    private List<FormattedCharSequence> cachedSubtitleLines = List.of();
    private List<FormattedCharSequence> cachedDescLines = List.of();
    private List<String> cachedObjectiveLabels = List.of();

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
        textRevision = -1L;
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

        if (!panelDefaultsSet) {
            showChapters = this.width >= 560;
            showDetails = this.width >= 440;
            panelDefaultsSet = true;
        }
        recomputePanelLayout();
        ensureValidSelection(snapshot);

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
    }

    private void recomputePanelLayout() {
        this.chaptersW = showChapters ? Math.min(192, this.width / (showDetails ? 3 : 2)) : 0;
        this.detailsW = showDetails ? Math.min(208, this.width / (showChapters ? 3 : 2)) : 0;
        this.graphX = chaptersW;
        this.graphY = HEADER_H + GRAPH_TOOLS_H;
        this.graphW = this.width - chaptersW - detailsW;
        this.graphH = Math.max(1, this.height - graphY - FOOTER_H);
        if (this.searchBox != null) {
            this.searchBox.setWidth(this.width < 430 ? 94 : 132);
        }
        if (fitViewport) {
            fitChapter(ClientQuestCache.getSnapshot());
        }
    }

    private void onSearchChanged(String raw) {
        this.searchQuery = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        searchSnapshot = null;
        refreshSearch(ClientQuestCache.getSnapshot());
    }

    private void refreshSearch(QuestRegistrySnapshot snapshot) {
        if (searchSnapshot != snapshot) {
            searchResults = archiveCache.search(snapshot, searchQuery, 8);
            searchSnapshot = snapshot;
        }
    }

    private void ensureTextCacheContext(QuestRegistrySnapshot snapshot) {
        long revision = ClientBootstrap.archiveTextRevision();
        Language language = Language.getInstance();
        if (textSnapshot != snapshot || textRevision != revision || textLanguage != language) {
            wrappedChapterTitles.clear();
            cachedDetailQuest = null;
            cachedTitleLines = List.of();
            cachedSubtitleLines = List.of();
            cachedDescLines = List.of();
            cachedObjectiveLabels = List.of();
            textSnapshot = snapshot;
            textRevision = revision;
            textLanguage = language;
        }
        if (cachedChapterWidth != chaptersW) {
            wrappedChapterTitles.clear();
            cachedChapterWidth = chaptersW;
        }
    }

    private void ensureDetailText(QuestDefinition quest, int innerW) {
        if (cachedDetailQuest == quest && cachedDetailWidth == innerW) {
            return;
        }
        cachedTitleLines = this.font.split(Component.literal(quest.title()), Math.max(40, innerW - 22));
        cachedSubtitleLines = this.font.split(Component.literal(quest.subtitle()), innerW);
        cachedDescLines = this.font.split(Component.literal(quest.description()), innerW);
        cachedObjectiveLabels = quest.objectives().stream().map(ObjectiveText::describe).toList();
        cachedDetailQuest = quest;
        cachedDetailWidth = innerW;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, COL_BG);

        QuestRegistrySnapshot snapshot = ClientQuestCache.getSnapshot();
        ensureValidSelection(snapshot);
        refreshSearch(snapshot);
        ensureTextCacheContext(snapshot);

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
        } else if (overChapterList(mouseX, mouseY)) {
            int index = chapterRowAt(snapshot, mouseY);
            if (index >= 0) {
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
        if (fittedSnapshot != snapshot) {
            // A datapack reload can move a selected quest to a different board.
            QuestDefinition selected = selectedQuestId == null ? null : snapshot.getQuest(selectedQuestId);
            if (selected != null) {
                selectedChapterId = selected.chapterId();
            }
            fittedSnapshot = snapshot;
            fittedOrVisitedChapter = null;
        }
        if (selectedChapterId == null || snapshot.getChapter(selectedChapterId) == null) {
            selectedChapterId = snapshot.chapters().get(0).id();
        }
        QuestDefinition selected = selectedQuestId == null ? null : snapshot.getQuest(selectedQuestId);
        if (selected == null || !selected.chapterId().equals(selectedChapterId)) {
            List<QuestDefinition> inChapter = snapshot.questsInChapter(selectedChapterId);
            selectedQuestId = inChapter.isEmpty() ? null : inChapter.get(0).id();
        }
        if (!selectedChapterId.equals(fittedOrVisitedChapter)) {
            prepareChapterViewport(snapshot);
            revealSelectedChapter(snapshot);
            ClientQuestCache.setLastSelectedChapterId(selectedChapterId);
            ClientQuestCache.setLastSelectedQuestId(selectedQuestId);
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
        int available = Math.max(1, this.height - FOOTER_H - CHAPTER_LIST_TOP);
        int count = Math.max(1, snapshot.chapters().size());
        return Math.min(47, Math.max(38, available / count));
    }

    private int maxChapterScroll(QuestRegistrySnapshot snapshot) {
        int available = Math.max(1, this.height - FOOTER_H - CHAPTER_LIST_TOP);
        return Math.max(0, snapshot.chapters().size() * chapterRowStep(snapshot) - available);
    }

    private boolean overChapterList(double x, double y) {
        return showChapters && x >= 4 && x < chaptersW - 4
                && y >= CHAPTER_LIST_TOP && y < this.height - FOOTER_H;
    }

    private int chapterRowAt(QuestRegistrySnapshot snapshot, double mouseY) {
        int rowStep = chapterRowStep(snapshot);
        int offset = (int) mouseY - CHAPTER_LIST_TOP + chapterScroll;
        int index = offset / rowStep;
        return offset % rowStep < rowStep - 3 && index < snapshot.chapters().size() ? index : -1;
    }

    private void revealSelectedChapter(QuestRegistrySnapshot snapshot) {
        int available = Math.max(1, this.height - FOOTER_H - CHAPTER_LIST_TOP);
        int rowStep = chapterRowStep(snapshot);
        for (int i = 0; i < snapshot.chapters().size(); i++) {
            if (snapshot.chapters().get(i).id().equals(selectedChapterId)) {
                int rowTop = i * rowStep;
                chapterScroll = Math.min(rowTop, Math.max(chapterScroll, rowTop + rowStep - available));
                break;
            }
        }
        chapterScroll = Math.max(0, Math.min(maxChapterScroll(snapshot), chapterScroll));
    }

    private void renderChapterSidebar(GuiGraphics graphics, QuestRegistrySnapshot snapshot, int mouseX, int mouseY) {
        graphics.fill(0, HEADER_H, chaptersW, this.height - FOOTER_H, COL_PANEL);
        graphics.fill(chaptersW - 1, HEADER_H, chaptersW, this.height - FOOTER_H, COL_BORDER);
        graphics.drawString(this.font, "CHAPTERS", 8, HEADER_H + 6, COL_MUTED, false);

        int rowStep = chapterRowStep(snapshot);
        int rowH = rowStep - 3;
        int listBottom = this.height - FOOTER_H;
        int maxScroll = maxChapterScroll(snapshot);
        chapterScroll = Math.min(chapterScroll, maxScroll);
        int y = CHAPTER_LIST_TOP - chapterScroll;
        graphics.enableScissor(0, CHAPTER_LIST_TOP, chaptersW, listBottom);
        for (ChapterDefinition ch : snapshot.chapters()) {
            if (y + rowH <= CHAPTER_LIST_TOP || y >= listBottom) {
                y += rowStep;
                continue;
            }
            boolean selected = ch.id().equals(selectedChapterId);
            boolean hovered = overChapterList(mouseX, mouseY) && mouseY >= y && mouseY < y + rowH;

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
            List<FormattedCharSequence> titleLines = wrappedChapterTitles.get(ch.id());
            if (titleLines == null) {
                titleLines = this.font.split(Component.literal(ch.title()), titleW);
                wrappedChapterTitles.put(ch.id(), titleLines);
            }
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
        graphics.disableScissor();
        if (maxScroll > 0) {
            int listHeight = listBottom - CHAPTER_LIST_TOP;
            int thumbHeight = Math.max(8, listHeight * listHeight / (listHeight + maxScroll));
            int thumbY = CHAPTER_LIST_TOP + (listHeight - thumbHeight) * chapterScroll / maxScroll;
            graphics.fill(chaptersW - 3, thumbY, chaptersW - 1, thumbY + thumbHeight, COL_MUTED);
        }
    }

    private void renderQuestGraph(GuiGraphics graphics, QuestRegistrySnapshot snapshot, int mouseX, int mouseY) {
        graphics.fill(graphX, HEADER_H, graphX + graphW, graphY + graphH, COL_BG);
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
        long renderStarted = OverwatchDiagnostics.startTiming();
        try {
            drawChapterBoard(graphics, chapter, archiveCache.boardBounds(snapshot, selectedChapterId), centerX, centerY, vp);
            drawChapterGraph(graphics, snapshot, mouseX, mouseY, centerX, centerY, vp);
        } finally {
            graphics.disableScissor();
            OverwatchDiagnostics.recordArchiveRender(renderStarted);
        }

        drawActionButton(graphics, graphX + 6, HEADER_H + 5, Math.min(94, graphW - 12), 18,
                "Show: " + switch (stateFilter) {
                    case ALL -> "All";
                    case AVAILABLE -> "Active";
                    case UNCLAIMED -> "Unclaimed";
                    case COMPLETED -> "Complete";
                }, mouseX, mouseY, false);
        if (chapter != null && graphW >= 150) {
            String title = font.plainSubstrByWidth(chapter.title(), graphW - 112);
            graphics.drawString(font, title, graphX + 108, HEADER_H + 10, COL_MUTED, false);
        }
    }

    private void drawChapterBoard(GuiGraphics graphics, @Nullable ChapterDefinition chapter,
                                  QuestGraphMath.BoardBounds board, int centerX, int centerY,
                                  ClientQuestCache.ViewportState vp) {
        int left = (int) Math.floor(QuestGraphMath.worldToScreenX(board.minX(), centerX, vp.panX, vp.zoom));
        int top = (int) Math.floor(QuestGraphMath.worldToScreenY(board.minY(), centerY, vp.panY, vp.zoom));
        int right = (int) Math.ceil(QuestGraphMath.worldToScreenX(board.maxX(), centerX, vp.panX, vp.zoom));
        int bottom = (int) Math.ceil(QuestGraphMath.worldToScreenY(board.maxY(), centerY, vp.panY, vp.zoom));
        if (right < graphX || bottom < graphY || left >= graphX + graphW || top >= graphY + graphH) {
            return;
        }
        graphics.fill(left, top, right, bottom, COL_PANEL);
        if (chapter != null && chapter.motifTexture() != null) {
            graphics.blit(chapter.motifTexture(), left, top, right - left, bottom - top, 0, 0,
                    BOARD_TEXTURE_WIDTH, BOARD_TEXTURE_HEIGHT, BOARD_TEXTURE_WIDTH, BOARD_TEXTURE_HEIGHT);
        }
        drawRectBorder(graphics, left, top, right, bottom, COL_BORDER);
    }

    private void ensureFilteredGraph(QuestRegistrySnapshot snapshot) {
        ArchiveGraphCache.FilterMode cacheFilter = switch (stateFilter) {
            case ALL -> ArchiveGraphCache.FilterMode.ALL;
            case AVAILABLE -> ArchiveGraphCache.FilterMode.AVAILABLE;
            case UNCLAIMED -> ArchiveGraphCache.FilterMode.UNCLAIMED;
            case COMPLETED -> ArchiveGraphCache.FilterMode.COMPLETED;
        };
        archiveCache.ensureFilteredGraph(snapshot, selectedChapterId, cacheFilter,
                ClientQuestCache.getProgressRevision(), ClientQuestCache.getPlayerData());
    }

    private void drawChapterGraph(GuiGraphics graphics, QuestRegistrySnapshot snapshot, int mouseX, int mouseY,
                                  int centerX, int centerY, ClientQuestCache.ViewportState vp) {
        ensureFilteredGraph(snapshot);
        List<ArchiveGraphCache.FilteredEdge> filteredEdges = archiveCache.filteredEdges();
        List<ArchiveGraphCache.FilteredNode> filteredNodes = archiveCache.filteredNodes();

        // 1. Dependency lines (pre-filtered & pre-resolved)
        for (int i = 0, n = filteredEdges.size(); i < n; i++) {
            ArchiveGraphCache.FilteredEdge edge = filteredEdges.get(i);
            QuestDefinition dep = edge.from();
            QuestDefinition q = edge.to();
            double x1 = QuestGraphMath.worldToScreenX(dep.layout().x(), centerX, vp.panX, vp.zoom);
            double y1 = QuestGraphMath.worldToScreenY(dep.layout().y(), centerY, vp.panY, vp.zoom);
            double x2 = QuestGraphMath.worldToScreenX(q.layout().x(), centerX, vp.panX, vp.zoom);
            double y2 = QuestGraphMath.worldToScreenY(q.layout().y(), centerY, vp.panY, vp.zoom);
            if (!QuestGraphMath.isEdgeVisible(x1, y1, x2, y2, graphX - 4, graphY - 4, graphX + graphW + 4, graphY + graphH + 4)) {
                continue;
            }
            boolean depDone = edge.fromCompleted();
            boolean focusEdge = q.id().equals(selectedQuestId) || dep.id().equals(selectedQuestId);
            int lineColor = focusEdge ? 0xFFE6C896 : (depDone ? 0xFF8BC397 : 0xCF9B8CA5);
            boolean mainPath = !q.optional() && !dep.optional();
            drawDependencyLine(graphics, x1, y1, x2, y2, lineColor, focusEdge || mainPath);
        }

        // 2. Quest nodes (with off-screen culling)
        int matchingCount = filteredNodes.size();
        for (int i = 0; i < matchingCount; i++) {
            ArchiveGraphCache.FilteredNode node = filteredNodes.get(i);
            QuestDefinition q = node.quest();
            double sx = QuestGraphMath.worldToScreenX(q.layout().x(), centerX, vp.panX, vp.zoom);
            double sy = QuestGraphMath.worldToScreenY(q.layout().y(), centerY, vp.panY, vp.zoom);
            int radius = QuestGraphMath.nodePixelRadius(q.layout().size(), vp.zoom);

            if (!QuestGraphMath.isNodeVisible(sx, sy, radius + 4, graphX, graphY, graphX + graphW, graphY + graphH)) {
                continue;
            }

            boolean selected = q.id().equals(selectedQuestId);
            int cx = (int) Math.round(sx);
            int cy = (int) Math.round(sy);
            boolean hovered = overGraph(mouseX, mouseY) && QuestGraphMath.isPointInsideNode(mouseX, mouseY, cx, cy, radius);
            drawQuestNode(graphics, q, node.state(), cx, cy, radius, selected, hovered, node.unclaimed(), node.crossChapter());
        }

        if (matchingCount == 0) {
            graphics.drawCenteredString(this.font, "No quests match the active filter.", graphX + graphW / 2, graphY + graphH / 2, COL_MUTED);
        }

    }

    private boolean overGraph(double x, double y) {
        return x >= graphX && x < graphX + graphW && y >= graphY && y < graphY + graphH;
    }

    private void drawDependencyLine(GuiGraphics graphics, double x1, double y1, double x2, double y2,
                                    int color, boolean mainPath) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        int length = (int) Math.round(Math.hypot(dx, dy));
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(x1, y1, 0);
            graphics.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
            graphics.fill(0, mainPath ? -1 : 0, length, 1, color);
            int marker = (int) (length * .68);
            graphics.fill(marker - 1, -2, marker + 2, 2, color);
        } finally {
            graphics.pose().popPose();
        }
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
            boolean unclaimed,
            boolean crossChapter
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

        if (r <= 5) {
            int accent = unclaimed ? COL_RED : border;
            graphics.fill(left, top, right, bottom, fill);
            drawRectBorder(graphics, left, top, right, bottom, accent);
            if (q.majorMilestone() && r >= 3) {
                graphics.fill(cx - 1, cy - 1, cx + 1, cy + 1, COL_PARCHMENT);
            }
            return;
        }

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
        } else if (r >= 9) {
            renderIcon(graphics, q.icon(), cx - 8, cy - 8);
        }

        if (crossChapter) {
            graphics.fill(left, bottom - 4, left + 4, bottom, COL_PARCHMENT);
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
        ensureDetailText(quest, innerW);
        List<FormattedCharSequence> titleLines = cachedTitleLines;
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
            List<FormattedCharSequence> subLines = cachedSubtitleLines;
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
        for (FormattedCharSequence line : cachedDescLines) {
            graphics.drawString(this.font, line, px + 8, curY, COL_TEXT, false);
            curY += 10;
        }
        curY += 6;

        // Cross-chapter links remain available once their prerequisite is completed.
        if (!quest.dependencies().isEmpty()) {
            graphics.drawString(this.font, "PREREQUISITES", px + 8, curY,
                    state == QuestState.LOCKED ? COL_RED : COL_MUTED, false);
            curY += 11;
            for (ResourceLocation depId : quest.dependencies()) {
                QuestDefinition dep = snapshot.getQuest(depId);
                String depName = dep != null ? dep.title() : depId.getPath();
                boolean depDone = dep != null && ClientQuestCache.getQuestState(dep).isCompletedOrClaimed();
                ChapterDefinition depChapter = dep == null || dep.chapterId().equals(quest.chapterId())
                        ? null : snapshot.getChapter(dep.chapterId());
                String prefix = depDone ? "[OK] " : "[--] ";
                if (depChapter != null) {
                    prefix += "Ch " + (depChapter.orderIndex() + 1) + " > ";
                }
                graphics.drawString(this.font, this.font.plainSubstrByWidth(prefix + depName, innerW),
                        px + 8, curY, depDone ? COL_SAGE : depChapter != null ? COL_PARCHMENT : COL_MUTED, false);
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
        for (int objectiveIndex = 0; objectiveIndex < quest.objectives().size(); objectiveIndex++) {
            ObjectiveDefinition obj = quest.objectives().get(objectiveIndex);
            long cur = rec != null ? rec.getObjectiveProgress(obj.id()) : 0L;
            String label = cachedObjectiveLabels.get(objectiveIndex);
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

        int zoomRight = this.width - 8;
        double zoom = selectedChapterId != null ? ClientQuestCache.getOrCreateViewport(selectedChapterId).zoom : 1.0;
        String zoomLabel = Math.round(zoom * 100) + "%";
        drawActionButton(graphics, zoomRight - 46, fy + 3, 46, 18, "Fit", mouseX, mouseY, false);
        drawActionButton(graphics, zoomRight - 68, fy + 3, 18, 18, "+", mouseX, mouseY, false);
        if (this.width >= 430) {
            graphics.drawCenteredString(this.font, zoomLabel, zoomRight - 88, fy + 8, COL_MUTED);
        }
        drawActionButton(graphics, zoomRight - (this.width < 430 ? 90 : 122), fy + 3, 18, 18, "-", mouseX, mouseY, false);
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
        if (selectedChapterId == null || !overGraph(mouseX, mouseY)) {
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
        String status = switch (state) {
            case LOCKED -> "Locked";
            case AVAILABLE -> "Available";
            case IN_PROGRESS -> "In progress";
            case COMPLETED -> "Completed";
            case CLAIMED -> "Reward claimed";
        };
        lines.add(Component.literal(status + roleTag).withStyle(s -> s.withColor(0xD2B7A0)));
        for (ResourceLocation dependency : hovered.dependencies()) {
            QuestDefinition prerequisite = snapshot.getQuest(dependency);
            if (prerequisite != null && !prerequisite.chapterId().equals(hovered.chapterId())) {
                ChapterDefinition chapter = snapshot.getChapter(prerequisite.chapterId());
                if (chapter != null) {
                    lines.add(Component.literal("Chapter " + (chapter.orderIndex() + 1) + " > " + prerequisite.title()));
                }
            }
        }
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
        ensureFilteredGraph(snapshot);
        List<ArchiveGraphCache.FilteredNode> nodes = archiveCache.filteredNodes();
        for (int i = nodes.size() - 1; i >= 0; i--) {
            QuestDefinition q = nodes.get(i).quest();
            int sx = (int) Math.round(QuestGraphMath.worldToScreenX(q.layout().x(), centerX, vp.panX, vp.zoom));
            int sy = (int) Math.round(QuestGraphMath.worldToScreenY(q.layout().y(), centerY, vp.panY, vp.zoom));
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

        refreshSearch(snapshot);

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

        if (searchBox != null && searchBox.isFocused() && !searchBox.isMouseOver(mouseX, mouseY)) {
            searchBox.setFocused(false);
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
        int zoomRight = this.width - 8;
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
            if (inRect(mouseX, mouseY, zoomRight - (this.width < 430 ? 90 : 122), fy + 3, 18, 18)) {
                adjustZoom(-0.15);
                return true;
            }
        }

        // Chapter sidebar clicks
        if (overChapterList(mouseX, mouseY)) {
            int idx = chapterRowAt(snapshot, mouseY);
            if (idx >= 0) {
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
                && inRect(mouseX, mouseY, graphX + 6, HEADER_H + 5, Math.min(94, graphW - 12), 18)) {
            StateFilter[] filters = StateFilter.values();
            stateFilter = filters[(stateFilter.ordinal() + 1) % filters.length];
            playInterfaceClick();
            return true;
        }

        // Graph node selection or pan start
        if (overGraph(mouseX, mouseY)) {
            QuestDefinition hit = findHoveredQuest(snapshot, mouseX, mouseY);
            if (hit != null) {
                selectedQuestId = hit.id();
                ClientQuestCache.setLastSelectedQuestId(hit.id());
                detailScrollY = 0.0;
                if (button == 0 && !showDetails) {
                    showDetails = true;
                    recomputePanelLayout();
                }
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
        if (keyCode == 256 && searchBox != null && searchBox.isFocused()) {
            if (!searchBox.getValue().isEmpty()) {
                searchBox.setValue("");
            }
            searchBox.setFocused(false);
            setFocused(null);
            return true;
        }
        if (searchBox == null || !searchBox.isFocused()) {
            QuestRegistrySnapshot snapshot = ClientQuestCache.getSnapshot();
            if (keyCode == 70 && !hasControlDown()) { // F -> Fit to chapter
                fitChapter(snapshot);
                playInterfaceClick();
                return true;
            }
            if (keyCode == 61 || keyCode == 334) { // = / KP+
                adjustZoom(0.15);
                return true;
            }
            if (keyCode == 45 || keyCode == 333) { // - / KP-
                adjustZoom(-0.15);
                return true;
            }
            if ((keyCode == 91 || keyCode == 93) && !snapshot.chapters().isEmpty()) { // [ or ]
                int idx = 0;
                for (int i = 0; i < snapshot.chapters().size(); i++) {
                    if (snapshot.chapters().get(i).id().equals(selectedChapterId)) {
                        idx = i;
                        break;
                    }
                }
                int nextIdx = (idx + (keyCode == 93 ? 1 : -1) + snapshot.chapters().size()) % snapshot.chapters().size();
                selectChapter(snapshot, snapshot.chapters().get(nextIdx).id());
                playInterfaceClick();
                return true;
            }
            if (selectedChapterId != null && (keyCode >= 262 && keyCode <= 265)) { // Right/Left/Down/Up
                ClientQuestCache.ViewportState vp = ClientQuestCache.getOrCreateViewport(selectedChapterId);
                double step = 24.0 / vp.zoom;
                double dx = keyCode == 262 ? -step : (keyCode == 263 ? step : 0.0);
                double dy = keyCode == 264 ? -step : (keyCode == 265 ? step : 0.0);
                fitViewport = false;
                ClientQuestCache.setViewport(selectedChapterId, vp.panX + dx, vp.panY + dy, vp.zoom);
                return true;
            }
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
            fitViewport = false;
            ClientQuestCache.setViewport(selectedChapterId, nextPanX, nextPanY, vp.zoom);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (overChapterList(mouseX, mouseY)) {
            QuestRegistrySnapshot snapshot = ClientQuestCache.getSnapshot();
            chapterScroll = Math.max(0, Math.min(maxChapterScroll(snapshot),
                    chapterScroll - (int) Math.round(delta * chapterRowStep(snapshot))));
            return true;
        }
        if (showDetails && mouseX >= this.width - detailsW && mouseY >= HEADER_H && mouseY < this.height - FOOTER_H) {
            detailScrollY = Math.max(0.0, Math.min(detailScrollMax, detailScrollY - delta * 14.0));
            return true;
        }
        if (overGraph(mouseX, mouseY)) {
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
        if (selectedChapterId == null || snapshot.questsInChapter(selectedChapterId).isEmpty()) {
            return;
        }
        QuestGraphMath.BoardBounds board = archiveCache.boardBounds(snapshot, selectedChapterId);
        double zoom = QuestGraphMath.fitZoom(board.minX(), board.minY(), board.maxX(), board.maxY(), graphW, graphH, 5);
        ClientQuestCache.setViewport(selectedChapterId, -board.centerX() * QuestGraphMath.BASE_GRID_PIXELS,
                -board.centerY() * QuestGraphMath.BASE_GRID_PIXELS, zoom);
        fitViewport = true;
    }

    private void prepareChapterViewport(QuestRegistrySnapshot snapshot) {
        ClientQuestCache.ViewportState vp = ClientQuestCache.getOrCreateViewport(selectedChapterId);
        if (!StillWatchingConfig.rememberViewportPerChapter || fitViewport
                || (vp.panX == 0.0 && vp.panY == 0.0 && vp.zoom == 1.0)) {
            fitChapter(snapshot);
        }
        fittedOrVisitedChapter = selectedChapterId;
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
        fitViewport = false;
        ClientQuestCache.setViewport(selectedChapterId, panX, panY, nextZoom);
    }

    private void selectChapter(QuestRegistrySnapshot snapshot, ResourceLocation chapterId) {
        this.selectedChapterId = chapterId;
        ClientQuestCache.setLastSelectedChapterId(chapterId);
        fitViewport = false;
        prepareChapterViewport(snapshot);
        revealSelectedChapter(snapshot);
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
        fitViewport = false;
        fittedOrVisitedChapter = selectedChapterId;
        revealSelectedChapter(ClientQuestCache.getSnapshot());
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
