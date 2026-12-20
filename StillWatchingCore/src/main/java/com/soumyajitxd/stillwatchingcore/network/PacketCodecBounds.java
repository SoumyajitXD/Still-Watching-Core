/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.network;

import com.soumyajitxd.stillwatchingcore.quest.definition.ChapterDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.DependencyMode;
import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestDefinition;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestIcon;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestLayout;
import com.soumyajitxd.stillwatchingcore.quest.definition.QuestNodeStyle;
import com.soumyajitxd.stillwatchingcore.quest.definition.RewardDefinition;
import com.soumyajitxd.stillwatchingcore.quest.reward.RewardType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bounded network serialization helpers protecting against oversized or malformed payloads.
 */
public final class PacketCodecBounds {
    public static final int MAX_CHAPTERS = 64;
    public static final int MAX_QUESTS = 512;
    public static final int MAX_OBJECTIVES = 32;
    public static final int MAX_REWARDS = 16;
    public static final int MAX_LIST_ELEMENTS = 64;
    public static final int MAX_SHORT_STR = 256;
    public static final int MAX_DESC_STR = 2048;

    private PacketCodecBounds() {}

    public static void writeBoundedString(FriendlyByteBuf buf, String value, int maxLen) {
        String safe = value == null ? "" : value;
        if (safe.length() > maxLen) {
            throw new IllegalArgumentException("String exceeds max length " + maxLen);
        }
        buf.writeUtf(safe, maxLen);
    }

    public static String readBoundedString(FriendlyByteBuf buf, int maxLen) {
        String value = buf.readUtf(maxLen);
        if (value.length() > maxLen) {
            throw new IllegalArgumentException("Decoded string exceeds max length " + maxLen);
        }
        return value;
    }

    public static void writeNullableRl(FriendlyByteBuf buf, @Nullable ResourceLocation rl) {
        buf.writeBoolean(rl != null);
        if (rl != null) {
            writeBoundedString(buf, rl.toString(), MAX_SHORT_STR);
        }
    }

    @Nullable
    public static ResourceLocation readNullableRl(FriendlyByteBuf buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        return readValidRl(buf);
    }

    public static ResourceLocation readValidRl(FriendlyByteBuf buf) {
        String raw = readBoundedString(buf, MAX_SHORT_STR);
        ResourceLocation rl = ResourceLocation.tryParse(raw);
        if (rl == null) {
            throw new IllegalArgumentException("Invalid ResourceLocation: " + raw);
        }
        return rl;
    }

    public static int readBoundedCount(FriendlyByteBuf buf, int max) {
        int count = buf.readVarInt();
        if (count < 0 || count > max) {
            throw new IllegalArgumentException("Collection length " + count + " out of bounds [0, " + max + "]");
        }
        return count;
    }

    public static void writeIcon(FriendlyByteBuf buf, QuestIcon icon) {
        buf.writeEnum(icon.kind());
        writeBoundedString(buf, icon.id().toString(), MAX_SHORT_STR);
        buf.writeVarInt(icon.count());
    }

    public static QuestIcon readIcon(FriendlyByteBuf buf) {
        QuestIcon.Kind kind = buf.readEnum(QuestIcon.Kind.class);
        ResourceLocation id = readValidRl(buf);
        int count = buf.readVarInt();
        if (count < 1 || count > 64) {
            throw new IllegalArgumentException("QuestIcon count out of bounds [1, 64]: " + count);
        }
        return new QuestIcon(kind, id, count);
    }

    public static void writeChapter(FriendlyByteBuf buf, ChapterDefinition ch) {
        writeBoundedString(buf, ch.id().toString(), MAX_SHORT_STR);
        buf.writeVarInt(ch.orderIndex());
        writeBoundedString(buf, ch.title(), 128);
        writeBoundedString(buf, ch.subtitle(), 512);
        writeIcon(buf, ch.icon());
        writeNullableRl(buf, ch.motifTexture());
        writeNullableRl(buf, ch.bannerTexture());
    }

    public static ChapterDefinition readChapter(FriendlyByteBuf buf) {
        ResourceLocation id = readValidRl(buf);
        int orderIndex = buf.readVarInt();
        String title = readBoundedString(buf, 128);
        String subtitle = readBoundedString(buf, 512);
        QuestIcon icon = readIcon(buf);
        ResourceLocation motif = readNullableRl(buf);
        ResourceLocation banner = readNullableRl(buf);
        return new ChapterDefinition(id, orderIndex, title, subtitle, icon, motif, banner);
    }

    public static void writeQuest(FriendlyByteBuf buf, QuestDefinition q) {
        writeBoundedString(buf, q.id().toString(), MAX_SHORT_STR);
        writeBoundedString(buf, q.chapterId().toString(), MAX_SHORT_STR);
        writeBoundedString(buf, q.title(), 128);
        writeBoundedString(buf, q.subtitle(), MAX_SHORT_STR);
        writeBoundedString(buf, q.description(), MAX_DESC_STR);
        writeIcon(buf, q.icon());

        buf.writeVarInt(q.dependencies().size());
        for (ResourceLocation dep : q.dependencies()) {
            writeBoundedString(buf, dep.toString(), MAX_SHORT_STR);
        }
        buf.writeEnum(q.dependencyMode());

        buf.writeVarInt(q.objectives().size());
        for (ObjectiveDefinition obj : q.objectives()) {
            writeObjective(buf, obj);
        }

        buf.writeVarInt(q.rewards().size());
        for (RewardDefinition reward : q.rewards()) {
            writeReward(buf, reward);
        }

        buf.writeDouble(q.layout().x());
        buf.writeDouble(q.layout().y());
        buf.writeDouble(q.layout().size());
        buf.writeEnum(q.layout().style());
        buf.writeBoolean(q.optional());
        buf.writeBoolean(q.hidden());
        buf.writeBoolean(q.majorMilestone());
    }

    public static QuestDefinition readQuest(FriendlyByteBuf buf) {
        ResourceLocation id = readValidRl(buf);
        ResourceLocation chapterId = readValidRl(buf);
        String title = readBoundedString(buf, 128);
        String subtitle = readBoundedString(buf, MAX_SHORT_STR);
        String description = readBoundedString(buf, MAX_DESC_STR);
        QuestIcon icon = readIcon(buf);

        int depCount = readBoundedCount(buf, MAX_LIST_ELEMENTS);
        List<ResourceLocation> deps = new ArrayList<>(depCount);
        for (int i = 0; i < depCount; i++) {
            deps.add(readValidRl(buf));
        }
        DependencyMode depMode = buf.readEnum(DependencyMode.class);

        int objCount = readBoundedCount(buf, MAX_OBJECTIVES);
        List<ObjectiveDefinition> objectives = new ArrayList<>(objCount);
        for (int i = 0; i < objCount; i++) {
            objectives.add(readObjective(buf));
        }

        int rewardCount = readBoundedCount(buf, MAX_REWARDS);
        List<RewardDefinition> rewards = new ArrayList<>(rewardCount);
        for (int i = 0; i < rewardCount; i++) {
            rewards.add(readReward(buf));
        }

        double x = buf.readDouble();
        double y = buf.readDouble();
        double size = buf.readDouble();
        QuestNodeStyle style = buf.readEnum(QuestNodeStyle.class);
        boolean optional = buf.readBoolean();
        boolean hidden = buf.readBoolean();
        boolean majorMilestone = buf.readBoolean();

        return new QuestDefinition(
                id, chapterId, title, subtitle, description, icon,
                deps, depMode, objectives, rewards,
                new QuestLayout(x, y, size, style),
                optional, hidden, majorMilestone, null
        );
    }

    private static void writeObjective(FriendlyByteBuf buf, ObjectiveDefinition obj) {
        writeBoundedString(buf, obj.id(), 64);
        writeBoundedString(buf, obj.type().toString(), MAX_SHORT_STR);
        buf.writeVarLong(obj.target());
        buf.writeBoolean(obj.consume());
        writeBoundedString(buf, obj.label(), MAX_SHORT_STR);
        writeNullableRl(buf, obj.item());
        writeRlList(buf, obj.items());
        writeNullableRl(buf, obj.itemTag());
        writeNullableRl(buf, obj.potion());
        buf.writeVarInt(obj.minEnchantLevel());
        writeNullableRl(buf, obj.entity());
        writeRlList(buf, obj.entities());
        writeNullableRl(buf, obj.entityTag());
        buf.writeBoolean(obj.hostilePolicy());
        buf.writeBoolean(obj.nightOnly());
        writeNullableRl(buf, obj.dimension());
        writeNullableRl(buf, obj.block());
        writeNullableRl(buf, obj.blockTag());
        writeNullableRl(buf, obj.advancement());
        writeBoundedString(buf, obj.slot() == null ? "" : obj.slot(), 32);
        buf.writeVarInt(obj.equipmentSlots().size());
        for (var entry : obj.equipmentSlots().entrySet()) {
            writeBoundedString(buf, entry.getKey(), 32);
            writeBoundedString(buf, entry.getValue().toString(), MAX_SHORT_STR);
        }
        writeBoundedString(buf, obj.action() == null ? "" : obj.action(), 64);
        buf.writeBoolean(obj.anyItem());
    }

    private static ObjectiveDefinition readObjective(FriendlyByteBuf buf) {
        String id = readBoundedString(buf, 64);
        ResourceLocation type = readValidRl(buf);
        long target = buf.readVarLong();
        if (target < 0L) {
            throw new IllegalArgumentException("Negative objective target: " + target);
        }
        boolean consume = buf.readBoolean();
        String label = readBoundedString(buf, MAX_SHORT_STR);
        ResourceLocation item = readNullableRl(buf);
        List<ResourceLocation> items = readRlList(buf);
        ResourceLocation itemTag = readNullableRl(buf);
        ResourceLocation potion = readNullableRl(buf);
        int minEnchant = buf.readVarInt();
        if (minEnchant < 0) {
            throw new IllegalArgumentException("Negative minEnchantLevel: " + minEnchant);
        }
        ResourceLocation entity = readNullableRl(buf);
        List<ResourceLocation> entities = readRlList(buf);
        ResourceLocation entityTag = readNullableRl(buf);
        boolean hostilePolicy = buf.readBoolean();
        boolean nightOnly = buf.readBoolean();
        ResourceLocation dimension = readNullableRl(buf);
        ResourceLocation block = readNullableRl(buf);
        ResourceLocation blockTag = readNullableRl(buf);
        ResourceLocation advancement = readNullableRl(buf);
        String rawSlot = readBoundedString(buf, 32);
        String slot = rawSlot.isBlank() ? null : rawSlot;

        int eqCount = readBoundedCount(buf, 16);
        Map<String, ResourceLocation> eqSlots = new LinkedHashMap<>();
        for (int i = 0; i < eqCount; i++) {
            String k = readBoundedString(buf, 32);
            ResourceLocation v = readValidRl(buf);
            eqSlots.put(k, v);
        }
        String rawAction = readBoundedString(buf, 64);
        String action = rawAction.isBlank() ? null : rawAction;
        boolean anyItem = buf.readBoolean();

        return new ObjectiveDefinition(
                id, type, target, consume, label,
                item, items, itemTag, potion, minEnchant,
                entity, entities, entityTag, hostilePolicy, nightOnly,
                dimension, block, blockTag, advancement,
                slot, eqSlots, action, anyItem
        );
    }

    private static void writeReward(FriendlyByteBuf buf, RewardDefinition reward) {
        writeBoundedString(buf, reward.id(), 64);
        writeBoundedString(buf, reward.type().toString(), MAX_SHORT_STR);
        if (RewardType.ITEM.equals(reward.type())) {
            writeBoundedString(buf, reward.itemId().toString(), MAX_SHORT_STR);
            buf.writeVarInt(reward.count());
        } else {
            buf.writeVarInt(reward.amount());
        }
    }

    private static RewardDefinition readReward(FriendlyByteBuf buf) {
        String id = readBoundedString(buf, 64);
        ResourceLocation type = readValidRl(buf);
        if (RewardType.ITEM.equals(type)) {
            ResourceLocation itemId = readValidRl(buf);
            int count = buf.readVarInt();
            if (count <= 0) {
                throw new IllegalArgumentException("Invalid item reward count: " + count);
            }
            return RewardDefinition.item(id, itemId, count);
        }
        int amount = buf.readVarInt();
        if (amount <= 0) {
            throw new IllegalArgumentException("Invalid XP reward amount: " + amount);
        }
        if (RewardType.XP_POINTS.equals(type)) {
            return RewardDefinition.xpPoints(id, amount);
        }
        if (RewardType.XP_LEVELS.equals(type)) {
            return RewardDefinition.xpLevels(id, amount);
        }
        throw new IllegalArgumentException("Unknown reward type: " + type);
    }

    private static void writeRlList(FriendlyByteBuf buf, List<ResourceLocation> list) {
        buf.writeVarInt(list.size());
        for (ResourceLocation rl : list) {
            writeBoundedString(buf, rl.toString(), MAX_SHORT_STR);
        }
    }

    private static List<ResourceLocation> readRlList(FriendlyByteBuf buf) {
        int count = readBoundedCount(buf, MAX_LIST_ELEMENTS);
        List<ResourceLocation> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(readValidRl(buf));
        }
        return list;
    }
}
