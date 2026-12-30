// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.compat.equipment;

import com.soumyajitxd.stillwatchingcore.compat.ModEnvironment;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.apache.logging.log4j.LogManager;

import java.util.concurrent.atomic.AtomicBoolean;

/** Isolate the integrated-server cache from its locally published equipment packet. */
public final class LurkerEquipmentCacheIsolation {
    private static final AtomicBoolean OFF_THREAD_WARNING = new AtomicBoolean();
    static final String STARE_CLASS = "net.mcreator.midnightlurker.entity.MidnightLurkerStareEntity";

    private LurkerEquipmentCacheIsolation() {}

    private static final class RuntimeSupport {
        static final boolean SUPPORTED = checkVersion();

        private static boolean checkVersion() {
            ModEnvironment environment = ModEnvironment.live();
            String forge = environment.getModVersion("forge").orElse("");
            String lurker = environment.getModVersion("midnightlurker").orElse("");
            boolean supported = LurkerEquipmentMixinPlugin.supports(forge, lurker);
            if (!supported) {
                LogManager.getLogger("StillWatchingCore/LurkerEquipment").warn(
                        "Stare cache isolation inactive at runtime: Forge {} / Midnight Lurker {}.", forge, lurker);
            }
            return supported;
        }
    }

    public static ItemStack prepareCacheEntry(LivingEntity entity, EquipmentSlot slot, ItemStack packetStack) {
        // This method is invoked only on the cache setter, before packet publication.
        if (slot != EquipmentSlot.FEET || !STARE_CLASS.equals(entity.getClass().getName())) {
            return packetStack;
        }
        MinecraftServer server = entity.getServer();
        if (server == null || !server.isSingleplayer()) return packetStack;
        if (!server.isSameThread()) {
            if (OFF_THREAD_WARNING.compareAndSet(false, true)) {
                LogManager.getLogger("StillWatchingCore/LurkerEquipment").warn(
                        "Stare equipment cache setter invoked off its server thread; isolation skipped.");
            }
            return packetStack;
        }
        return cacheEntry(packetStack, slot, STARE_CLASS, true,
                LurkerEquipmentMixinPlugin.isIsolationInstalled() && RuntimeSupport.SUPPORTED);
    }

    static ItemStack cacheEntry(ItemStack packetStack, EquipmentSlot slot, String entityClass,
                                boolean integratedServer, boolean supportedVersion) {
        if (!integratedServer || !supportedVersion || slot != EquipmentSlot.FEET
                || !STARE_CLASS.equals(entityClass) || packetStack.isEmpty()) {
            return packetStack;
        }
        // Copy on the owning server thread while this stack has not yet been published.
        return packetStack.copy();
    }
}
