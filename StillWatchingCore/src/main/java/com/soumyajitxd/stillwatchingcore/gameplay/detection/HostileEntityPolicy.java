/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.gameplay.detection;

import com.soumyajitxd.stillwatchingcore.StillWatchingCore;
import com.soumyajitxd.stillwatchingcore.config.StillWatchingConfig;
import com.soumyajitxd.stillwatchingcore.performance.BoundedLookupCache;
import com.soumyajitxd.stillwatchingcore.performance.CacheLifecycleRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Classification policy for qualifying hostile mobs in Hostile Contact.
 */
public final class HostileEntityPolicy {
    public static final TagKey<EntityType<?>> QUALIFYING_HOSTILE_MOBS = TagKey.create(
            Registries.ENTITY_TYPE,
            new ResourceLocation(StillWatchingCore.MODID, "qualifying_hostile_mobs")
    );

    public static final TagKey<EntityType<?>> EXCLUDED_HOSTILE_MOBS = TagKey.create(
            Registries.ENTITY_TYPE,
            new ResourceLocation(StillWatchingCore.MODID, "excluded_hostile_mobs")
    );

    private enum TagVerdict {
        EXCLUDED,
        QUALIFYING,
        NEUTRAL
    }

    private static final BoundedLookupCache<EntityType<?>, TagVerdict> TAG_VERDICT_CACHE =
            CacheLifecycleRegistry.register(new BoundedLookupCache<>(256));

    private HostileEntityPolicy() {}

    public static boolean isQualifyingHostile(LivingEntity entity) {
        if (entity == null || entity instanceof Player || entity instanceof ArmorStand) {
            return false;
        }

        EntityType<?> type = entity.getType();
        TagVerdict verdict = TAG_VERDICT_CACHE.getOrCompute(type, HostileEntityPolicy::computeTagVerdict);
        if (verdict == TagVerdict.EXCLUDED) {
            return false;
        }
        if (verdict == TagVerdict.QUALIFYING) {
            return true;
        }

        return entity instanceof Enemy && type.getCategory() == MobCategory.MONSTER;
    }

    private static TagVerdict computeTagVerdict(EntityType<?> type) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(type);
        if (type.is(EXCLUDED_HOSTILE_MOBS) || (key != null && StillWatchingConfig.excludedHostileEntities.contains(key))) {
            return TagVerdict.EXCLUDED;
        }
        if (type.is(QUALIFYING_HOSTILE_MOBS) || (key != null && StillWatchingConfig.additionalHostileEntities.contains(key))) {
            return TagVerdict.QUALIFYING;
        }
        return TagVerdict.NEUTRAL;
    }

    public static void invalidateCache() {
        TAG_VERDICT_CACHE.invalidateAll();
    }
}
