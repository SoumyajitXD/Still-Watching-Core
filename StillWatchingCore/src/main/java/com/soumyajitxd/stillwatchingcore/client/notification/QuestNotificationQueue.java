/* Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */
package com.soumyajitxd.stillwatchingcore.client.notification;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/** Client-thread queue. Ordinary bursts are condensed; chapter and campaign cards retain priority. */
public final class QuestNotificationQueue {
    public enum Kind { QUEST_COMPLETED, MILESTONE_COMPLETED, CHAPTER_COMPLETED, CAMPAIGN_COMPLETED, REWARD_CLAIMED }
    public record Entry(Kind kind, String key, String header, String title, String chapter,
                        String itemIcon, boolean rewardReady, long displayDurationMs) {}
    // A campaign contains 128 quests and four chapters. This accommodates all distinct
    // milestone cards in a legitimate campaign burst while imposing a hard memory bound.
    private static final int MAX_QUEUED = 136;
    private static final int MAX_ORDINARY_CARDS = 3;
    private static final String SUMMARY_KEY = "internal:completion-summary";
    private static final Deque<Entry> QUEUE = new ArrayDeque<>();
    private static final Set<String> summarized = new HashSet<>();
    @Nullable private static Entry active;
    private static long activeStartedAtMs;
    private static long summaryDurationMs;
    private static boolean soundPending;
    private QuestNotificationQueue() {}

    public static synchronized void clear() {
        QUEUE.clear(); summarized.clear(); active = null; activeStartedAtMs = 0L;
        summaryDurationMs = 0L; soundPending = false;
    }

    public static synchronized boolean push(Entry entry) {
        if (active != null && active.key().equals(entry.key())) return false;
        if (summarized.contains(entry.key()) || QUEUE.stream().anyMatch(e -> e.key().equals(entry.key()))) return false;
        if (active == null) {
            activate(entry, System.currentTimeMillis());
            return true;
        }
        if (entry.kind() == Kind.QUEST_COMPLETED) {
            long ordinary = QUEUE.stream().filter(e -> e.kind() == Kind.QUEST_COMPLETED).count();
            if (active.kind() == Kind.QUEST_COMPLETED && !active.key().equals(SUMMARY_KEY)) ordinary++;
            if (ordinary >= MAX_ORDINARY_CARDS || QUEUE.size() >= MAX_QUEUED) {
                // The server's campaign has at most 128 quest identities. Never allow an
                // untrusted or faulty sender to grow this set without bound.
                if (summarized.size() >= MAX_QUEUED) return false;
                summarized.add(entry.key()); summaryDurationMs = entry.displayDurationMs();
                return true;
            }
        }
        if (QUEUE.size() >= MAX_QUEUED) {
            Entry least = QUEUE.stream().min(java.util.Comparator.comparingInt(e -> priority(e.kind()))).orElseThrow();
            if (priority(entry.kind()) <= priority(least.kind())) return false;
            QUEUE.remove(least);
            if (least.kind() == Kind.QUEST_COMPLETED && summarized.size() < MAX_QUEUED) {
                summarized.add(least.key()); summaryDurationMs = least.displayDurationMs();
            }
        }
        QUEUE.offerLast(entry);
        return true;
    }

    private static int priority(Kind kind) {
        return switch (kind) {
            case QUEST_COMPLETED -> 0;
            case REWARD_CLAIMED -> 1;
            case MILESTONE_COMPLETED -> 2;
            case CHAPTER_COMPLETED -> 3;
            case CAMPAIGN_COMPLETED -> 4;
        };
    }
    private static void activate(@Nullable Entry entry, long now) {
        active = entry; activeStartedAtMs = now;
        // A summary replaces many sounds, rather than adding another sound to the burst.
        soundPending = entry != null && !entry.key().equals(SUMMARY_KEY);
    }
    @Nullable public static synchronized Entry currentEntry() { return currentEntryAt(System.currentTimeMillis()); }
    @Nullable static synchronized Entry currentEntryAt(long now) {
        if (active != null && now - activeStartedAtMs >= active.displayDurationMs()) {
            Entry next = QUEUE.pollFirst();
            if (next == null && !summarized.isEmpty()) {
                int count = summarized.size(); summarized.clear();
                next = new Entry(Kind.QUEST_COMPLETED, SUMMARY_KEY, "QUESTS COMPLETE",
                        count + " additional quest" + (count == 1 ? "" : "s") + " completed", "",
                        "minecraft:book", false, summaryDurationMs);
            }
            activate(next, now);
        }
        return active;
    }
    public static synchronized boolean consumeSoundPending() { boolean result = soundPending; soundPending = false; return result; }
    public static synchronized float currentProgressNormalized() {
        if (active == null) return 1.0f;
        long elapsed = System.currentTimeMillis() - activeStartedAtMs;
        return Math.max(0.0f, Math.min(1.0f, (float) elapsed / active.displayDurationMs()));
    }
}
