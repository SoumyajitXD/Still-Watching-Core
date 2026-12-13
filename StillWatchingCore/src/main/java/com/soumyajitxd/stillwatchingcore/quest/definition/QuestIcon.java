/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * Immutable visual icon reference for a chapter or quest node.
 */
public record QuestIcon(Kind kind, ResourceLocation id, int count) {
    public enum Kind {
        ITEM,
        TEXTURE
    }

    public QuestIcon {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(id, "id");
        if (count < 1 || count > 64) {
            throw new IllegalArgumentException("Icon count must be in [1, 64], got " + count);
        }
    }

    public static QuestIcon item(ResourceLocation itemId) {
        return new QuestIcon(Kind.ITEM, itemId, 1);
    }

    public static QuestIcon texture(ResourceLocation textureId) {
        return new QuestIcon(Kind.TEXTURE, textureId, 1);
    }
}
