package com.soumyajitxd.stillwatchingcore.client.notification;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class QuestNotificationQueueTest {
    private QuestNotificationQueue.Entry entry(QuestNotificationQueue.Kind kind, String key) {
        return new QuestNotificationQueue.Entry(kind, key, "header", "title", "chapter", "minecraft:book", true, 4000);
    }
    @AfterEach void clear() { QuestNotificationQueue.clear(); }
    @Test void suppressesDuplicatesAndPlaysOnlyOnce() {
        var e = entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "quest:a");
        assertTrue(QuestNotificationQueue.push(e));
        assertFalse(QuestNotificationQueue.push(e));
        assertSame(e, QuestNotificationQueue.currentEntry());
        assertTrue(QuestNotificationQueue.consumeSoundPending());
        assertFalse(QuestNotificationQueue.consumeSoundPending());
        assertTrue(QuestNotificationQueue.currentProgressNormalized() >= 0);
    }
    @Test void boundsQueueAndKeepsSignificantEvents() {
        assertTrue(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "active")));
        for (int i = 0; i < 5; i++) assertTrue(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "q" + i)));
        var milestone = entry(QuestNotificationQueue.Kind.CAMPAIGN_COMPLETED, "campaign");
        assertTrue(QuestNotificationQueue.push(milestone));
        assertFalse(QuestNotificationQueue.push(milestone));
        assertFalse(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "q0")));
        assertFalse(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "q2")));
    }
    @Test void lowPriorityBurstCannotEvictCampaignOrChapters() {
        QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "active"));
        for (int i = 0; i < 5; i++) QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.CHAPTER_COMPLETED, "chapter" + i));
        assertTrue(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.REWARD_CLAIMED, "reward")));
        assertTrue(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.CAMPAIGN_COMPLETED, "campaign")));
        assertFalse(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.CAMPAIGN_COMPLETED, "campaign")));
    }
    @Test void expirationAdvancesOnceAndArmsSoundForNextCard() {
        var first = entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "first");
        var second = entry(QuestNotificationQueue.Kind.MILESTONE_COMPLETED, "second");
        QuestNotificationQueue.push(first);
        QuestNotificationQueue.push(second);
        assertTrue(QuestNotificationQueue.consumeSoundPending());
        assertSame(second, QuestNotificationQueue.currentEntryAt(Long.MAX_VALUE - 10000));
        assertTrue(QuestNotificationQueue.consumeSoundPending());
        assertFalse(QuestNotificationQueue.consumeSoundPending());
        assertNull(QuestNotificationQueue.currentEntryAt(Long.MAX_VALUE));
        assertFalse(QuestNotificationQueue.consumeSoundPending());
    }
    @Test void clearRemovesActiveQueuedAndPendingSound() {
        QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "a"));
        QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "b"));
        QuestNotificationQueue.clear();
        assertNull(QuestNotificationQueue.currentEntry());
        assertFalse(QuestNotificationQueue.consumeSoundPending());
        assertTrue(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "a")));
    }
    @Test void summarizesBurstAccuratelyWithoutExtraAudioAndPreservesMilestones() {
        for (int i = 0; i < 20; i++)
            assertTrue(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "q" + i)));
        assertFalse(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "q19")));
        QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.CHAPTER_COMPLETED, "chapter"));
        QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.CAMPAIGN_COMPLETED, "campaign"));
        long now = System.currentTimeMillis();
        assertEquals("q0", QuestNotificationQueue.currentEntryAt(now).key());
        assertEquals("q1", QuestNotificationQueue.currentEntryAt(now += 5000).key());
        assertEquals("q2", QuestNotificationQueue.currentEntryAt(now += 5000).key());
        assertEquals("chapter", QuestNotificationQueue.currentEntryAt(now += 5000).key());
        assertEquals("campaign", QuestNotificationQueue.currentEntryAt(now += 5000).key());
        assertEquals("17 additional quests completed", QuestNotificationQueue.currentEntryAt(now += 5000).title());
        assertFalse(QuestNotificationQueue.consumeSoundPending());
        assertNull(QuestNotificationQueue.currentEntryAt(now + 5000));
    }
    @Test void clearStartsAnIndependentSessionIncludingSummarizedEvents() {
        for (int i = 0; i < 8; i++) QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "q" + i));
        QuestNotificationQueue.clear();
        assertNull(QuestNotificationQueue.currentEntry());
        assertTrue(QuestNotificationQueue.push(entry(QuestNotificationQueue.Kind.QUEST_COMPLETED, "q7")));
        assertTrue(QuestNotificationQueue.consumeSoundPending());
    }
}
