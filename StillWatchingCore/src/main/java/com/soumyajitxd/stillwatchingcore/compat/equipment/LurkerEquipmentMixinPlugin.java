// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.compat.equipment;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.MixinService;

public final class LurkerEquipmentMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LogManager.getLogger("StillWatchingCore/LurkerEquipment");
    private static final String SETTER_DESC =
            "(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;)V";

    private static final String LIVING_ENTITY = "net/minecraft/world/entity/LivingEntity";
    private static volatile boolean isolationInstalled;
    private boolean targetValidated;

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        LoadingModList loading = FMLLoader.getLoadingModList();
        if (loading == null) {
            LOGGER.warn("Stare cache isolation inactive: loading mod metadata unavailable; verify Forge and Midnight Lurker versions.");
            return false;
        }
        String lurker = version(loading, "midnightlurker");
        if (lurker.isEmpty()) return false;
        String forge = version(loading, "forge");
        if (!supports(forge, lurker)) {
            LOGGER.warn("Stare cache isolation inactive: unsupported Forge {} / Midnight Lurker {}.", forge, lurker);
            return false;
        }
        // Inspect bytecode, not a loaded game class. Refuse unknown cache setters before injection.
        // ModLauncher's MixinLaunchPluginLegacy rejects runTransformers=false with IllegalArgumentException,
        // so request transformed bytecode (runTransformers=true) and fall back to resource bytes if needed.
        try {
            ClassNode target = loadTargetClassNode(targetClassName, MixinService.getService().getBytecodeProvider());
            if (hasExpectedCacheSetter(target)) return true;
            LOGGER.warn("Stare cache isolation inactive: armor cache setter structure changed in {}; update the adapter.",
                    targetClassName);
        } catch (ClassNotFoundException | IOException | RuntimeException | LinkageError exception) {
            String detail = exception.getMessage();
            LOGGER.warn("Stare cache isolation inactive: cannot inspect {} ({}{}); verify the Forge installation.",
                    targetClassName, exception.getClass().getSimpleName(),
                    detail != null && !detail.isBlank() ? ": " + detail : "");
        }
        return false;
    }

    static ClassNode loadTargetClassNode(String targetClassName, IClassBytecodeProvider provider)
            throws ClassNotFoundException, IOException {
        try {
            // MixinLaunchPluginLegacy throws IllegalArgumentException when runTransformers=false on ModLauncher.
            return provider.getClassNode(targetClassName, true);
        } catch (IllegalArgumentException | UnsupportedOperationException exception) {
            String resourcePath = targetClassName.replace('.', '/') + ".class";
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            if (loader == null) {
                loader = LurkerEquipmentMixinPlugin.class.getClassLoader();
            }
            try (InputStream input = loader.getResourceAsStream(resourcePath)) {
                if (input == null) {
                    throw exception;
                }
                ClassNode node = new ClassNode();
                new ClassReader(input).accept(node, 0);
                return node;
            }
        }
    }

    public static boolean supports(String forgeVersion, String lurkerVersion) {
        // The relevant SRG class entries match byte-for-byte in these two tested Forge builds.
        return ("47.4.29".equals(forgeVersion) || "47.4.32".equals(forgeVersion))
                && "3.3.7".equals(lurkerVersion);
    }

    public static boolean isIsolationInstalled() {
        return isolationInstalled;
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

    static boolean hasExpectedCacheSetter(ClassNode target) {
        if (target == null || !LIVING_ENTITY.equals(target.name)) return false;
        List<MethodNode> setters = target.methods.stream().filter(LurkerEquipmentMixinPlugin::isCacheSetter).toList();
        if (setters.size() != 1) return false;
        MethodNode setter = setters.get(0);
        if ((setter.access & Opcodes.ACC_PRIVATE) == 0 || setter.maxLocals < 3) return false;
        List<AbstractInsnNode> code = Arrays.stream(setter.instructions.toArray())
                .filter(insn -> insn.getOpcode() >= 0).toList();
        boolean named = "setLastArmorItem".equals(setter.name);
        return code.size() == 8
                && isLoad(code.get(0), 0)
                && code.get(1) instanceof FieldInsnNode field
                && field.getOpcode() == Opcodes.GETFIELD
                && LIVING_ENTITY.equals(field.owner)
                && (named ? "lastArmorItemStacks" : "f_20947_").equals(field.name)
                && "Lnet/minecraft/core/NonNullList;".equals(field.desc)
                && isLoad(code.get(2), 1)
                && code.get(3) instanceof MethodInsnNode index
                && index.getOpcode() == Opcodes.INVOKEVIRTUAL
                && "net/minecraft/world/entity/EquipmentSlot".equals(index.owner)
                && (named ? "getIndex" : "m_20749_").equals(index.name)
                && "()I".equals(index.desc)
                && isLoad(code.get(4), 2)
                && code.get(5) instanceof MethodInsnNode write
                && write.getOpcode() == Opcodes.INVOKEVIRTUAL
                && "net/minecraft/core/NonNullList".equals(write.owner)
                && "set".equals(write.name)
                && "(ILjava/lang/Object;)Ljava/lang/Object;".equals(write.desc)
                && code.get(6).getOpcode() == Opcodes.POP
                && code.get(7).getOpcode() == Opcodes.RETURN;
    }

    private static boolean isLoad(AbstractInsnNode instruction, int local) {
        return instruction instanceof VarInsnNode load && load.getOpcode() == Opcodes.ALOAD && load.var == local;
    }
    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        targetValidated = hasExpectedCacheSetter(targetClass);
        if (!targetValidated) {
            LOGGER.warn("Stare cache isolation target changed before injection in {}; runtime isolation will remain inactive.", targetClassName);
        }
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        boolean installed = targetClass.methods.stream().filter(LurkerEquipmentMixinPlugin::isCacheSetter)
                .flatMap(method -> java.util.Arrays.stream(method.instructions.toArray()))
                .anyMatch(insn -> insn instanceof MethodInsnNode call
                        && call.name.contains("stillwatchingcore$detachStareArmorCache"));
        isolationInstalled = targetValidated && installed;
        if (isolationInstalled) {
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
