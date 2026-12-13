/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.quest.definition;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * Immutable quest chapter definition.
 */
public record ChapterDefinition(
        ResourceLocation id,
        int orderIndex,
        String title,
        String subtitle,
        QuestIcon icon,
        @Nullable ResourceLocation motifTexture,
        @Nullable ResourceLocation bannerTexture
) {
    public ChapterDefinition {
        Objects.requireNonNull(id, "id");
        if (orderIndex < 0) {
            throw new IllegalArgumentException("Chapter orderIndex must be >= 0");
        }
        if (title == null || title.isBlank() || title.length() > 128) {
            throw new IllegalArgumentException("Chapter title must be 1..128 characters");
        }
        subtitle = subtitle == null ? "" : subtitle;
        Objects.requireNonNull(icon, "icon");
    }
}
