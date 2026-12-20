// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.compat.equipment;

import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class LurkerEquipmentMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LogManager.getLogger("StillWatchingCore/LurkerEquipment");
    private static final String SETTER_DESC =
            "(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;)V";

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        LoadingModList loading = FMLLoader.getLoadingModList();
        if (loading == null) {
            // At earlier transformation timings the runtime metadata guard still applies.
            LOGGER.warn("Loading mod metadata unavailable; Stare cache isolation will check exact versions at first use.");
            return true;
        }
        String lurker = version(loading, "midnightlurker");
        if (lurker.isEmpty()) return false;
        String forge = version(loading, "forge");
        if (!supports(forge, lurker)) {
            LOGGER.warn("Stare cache isolation inactive: unsupported Forge {} / Midnight Lurker {}.", forge, lurker);
            return false;
        }
        return true;
    }

    public static boolean supports(String forgeVersion, String lurkerVersion) {
        return "47.4.29".equals(forgeVersion) && "3.3.7".equals(lurkerVersion);
    }

    private static String version(LoadingModList loading, String id) {
        return loading.getMods().stream()
                .filter(info -> id.equals(info.getModId()))
                .findFirst().map(info -> info.getVersion().toString()).orElse("");
    }

    static boolean isCacheSetter(MethodNode method) {
        return (method.access & Opcodes.ACC_STATIC) == 0 && SETTER_DESC.equals(method.desc)
                && ("setLastArmorItem".equals(method.name) || "m_21128_".equals(method.name));
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (targetClass.methods.stream().noneMatch(LurkerEquipmentMixinPlugin::isCacheSetter)) {
            LOGGER.warn("Stare cache isolation target signature missing in {}; update the compatibility adapter.", targetClassName);
        }
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        boolean installed = targetClass.methods.stream().filter(LurkerEquipmentMixinPlugin::isCacheSetter)
                .flatMap(method -> java.util.Arrays.stream(method.instructions.toArray()))
                .anyMatch(insn -> insn instanceof MethodInsnNode call
                        && call.name.contains("stillwatchingcore$detachStareArmorCache"));
        if (installed) {
            LOGGER.info("Stare integrated-server FEET cache isolation installed.");
        } else {
            LOGGER.warn("Stare equipment cache isolation was not injected; inspect mixin target signature and refmap.");
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
}
