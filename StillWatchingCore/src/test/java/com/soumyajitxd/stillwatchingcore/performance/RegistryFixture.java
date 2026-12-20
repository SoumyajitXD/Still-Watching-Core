// Copyright 2026 SoumyajitXD
// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.performance;

import net.minecraft.world.item.*;
import net.minecraftforge.registries.ForgeRegistries;

public final class RegistryFixture {
    public static synchronized void init() {
        net.minecraft.SharedConstants.tryDetectVersion();
        try {
            net.minecraft.server.Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError error) {
            // Untransformed Forge initializes networking AFTER GameData.vanillaSnapshot.
            Throwable cause = error;
            while (cause.getCause() != null) cause = cause.getCause();
            if (!(cause instanceof NoSuchMethodException)
                    || !cause.getMessage().contains("net.minecraftforge.network.NetworkEvent.<init>")) throw error;
        }
        if (!"minecraft:stone".equals(String.valueOf(ForgeRegistries.ITEMS.getKey(Items.STONE)))
                || new ItemStack(Items.STONE).getCount() != 1) throw new AssertionError();
    }
}
