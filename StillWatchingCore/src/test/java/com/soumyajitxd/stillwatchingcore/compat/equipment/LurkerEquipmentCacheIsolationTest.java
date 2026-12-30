// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.compat.equipment;

import com.mojang.datafixers.util.Pair;
import com.soumyajitxd.stillwatchingcore.performance.RegistryFixture;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.DefaultEventLoopGroup;
import io.netty.channel.local.LocalAddress;
import io.netty.channel.local.LocalChannel;
import io.netty.channel.local.LocalServerChannel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.spongepowered.asm.service.IClassBytecodeProvider;

import java.util.ConcurrentModificationException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class LurkerEquipmentCacheIsolationTest {
    private static final String STARE = LurkerEquipmentCacheIsolation.STARE_CLASS;
    private static final String SETTER_DESC =
            "(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;)V";

    @BeforeAll
    static void initializeRegistries() {
        RegistryFixture.init();
    }

    @Test
    void integratedLocalChannelSharesTheActualPacketAndEquipmentStack() throws Exception {
        ItemStack packetStack = new ItemStack(Items.IRON_BOOTS);
        ClientboundSetEquipmentPacket packet = packet(packetStack);
        CompletableFuture<Object> received = new CompletableFuture<>();
        DefaultEventLoopGroup group = new DefaultEventLoopGroup(2);
        Channel server = null;
        Channel client = null;
        try {
            server = new ServerBootstrap().group(group).channel(LocalServerChannel.class)
                    .childHandler(new ChannelInboundHandlerAdapter() {
                        @Override
                        public void channelActive(ChannelHandlerContext context) {
                            context.writeAndFlush(packet);
                        }
                    }).bind(LocalAddress.ANY).sync().channel();
            client = new Bootstrap().group(group).channel(LocalChannel.class)
                    .handler(new ChannelInitializer<LocalChannel>() {
                        @Override
                        protected void initChannel(LocalChannel channel) {
                            channel.pipeline().addLast(new ChannelInboundHandlerAdapter() {
                                @Override
                                public void channelRead(ChannelHandlerContext context, Object message) {
                                    received.complete(message);
                                }
                            });
                        }
                    }).connect(server.localAddress()).sync().channel();
            Object delivered = received.get(5, TimeUnit.SECONDS);
            assertSame(packet, delivered);
            assertSame(packetStack, ((ClientboundSetEquipmentPacket) delivered).getSlots().get(0).getSecond());
        } finally {
            if (client != null) client.close().awaitUninterruptibly();
            if (server != null) server.close().awaitUninterruptibly();
            group.shutdownGracefully(0, 5, TimeUnit.SECONDS).syncUninterruptibly();
        }
    }

    @Test
    void originalSharedPacketCacheReproducesEquipmentComparisonException() throws Exception {
        compareDuringClientEnchant(false);
    }

    @Test
    void detachedCacheSurvivesSameConcurrentClientEnchant() throws Exception {
        compareDuringClientEnchant(true);
    }

    private static void compareDuringClientEnchant(boolean corrected) throws Exception {
        ItemStack liveServerStack = new ItemStack(Items.IRON_BOOTS);
        liveServerStack.enchant(Enchantments.DEPTH_STRIDER, 1);
        ItemStack packetStack = liveServerStack.copy();
        ItemStack cached = corrected
                ? LurkerEquipmentCacheIsolation.cacheEntry(packetStack, EquipmentSlot.FEET, STARE, true, true)
                : packetStack;

        ClientboundSetEquipmentPacket packet = packet(packetStack);
        ItemStack clientStack = packet.getSlots().get(0).getSecond();
        CountDownLatch comparing = new CountDownLatch(1);
        CountDownLatch mutated = new CountDownLatch(1);

        // Trigger precisely while ArrayList.equalsArrayList compares the server-owned first
        // operand with the cached second operand, as LivingEntity.equipmentHasChanged does.
        CompoundTag original = liveServerStack.getEnchantmentTags().getCompound(0);
        CompoundTag probe = new CompoundTag() {
            @Override
            public boolean equals(Object other) {
                comparing.countDown();
                await(mutated);
                return super.equals(other);
            }

            @Override
            public int hashCode() {
                return super.hashCode();
            }
        };
        probe.merge(original);
        liveServerStack.getEnchantmentTags().set(0, probe);

        ExecutorService clientThread = Executors.newSingleThreadExecutor();
        try {
            var mutation = clientThread.submit(() -> {
                await(comparing);
                try {
                    clientStack.enchant(Enchantments.DEPTH_STRIDER, 1);
                } finally {
                    mutated.countDown();
                }
            });
            if (corrected) {
                assertNotSame(cached, clientStack);
                assertTrue(ItemStack.matches(liveServerStack, cached));
                assertEquals(1, cached.getEnchantmentTags().size());
            } else {
                assertSame(cached, clientStack);
                assertThrows(ConcurrentModificationException.class,
                        () -> ItemStack.matches(liveServerStack, cached));
                assertEquals(2, cached.getEnchantmentTags().size());
            }
            mutation.get(5, TimeUnit.SECONDS);
            assertEquals(2, clientStack.getEnchantmentTags().size());
            assertEquals(1, liveServerStack.getEnchantmentTags().size());
        } finally {
            comparing.countDown();
            clientThread.shutdownNow();
        }
    }

    @Test
    void preservesNestedTagsDurabilityAndSubsequentEquipmentChanges() {
        for (int i = 0; i < 100; i++) {
            ItemStack packetStack = new ItemStack(Items.IRON_BOOTS);
            packetStack.setDamageValue(i);
            CompoundTag unrelated = new CompoundTag();
            unrelated.putString("owner", "fixture");
            packetStack.getOrCreateTag().put("nested", unrelated);
            if (i % 2 == 0) packetStack.enchant(Enchantments.DEPTH_STRIDER, 1);
            ItemStack cached = LurkerEquipmentCacheIsolation.cacheEntry(
                    packetStack, EquipmentSlot.FEET, STARE, true, true);

            assertNotSame(packetStack, cached);
            assertTrue(ItemStack.matches(packetStack, cached));
            assertNotSame(packetStack.getTag(), cached.getTag());
            packetStack.getOrCreateTag().getCompound("nested").putString("owner", "changed");
            packetStack.setDamageValue(i + 1);
            packetStack.enchant(Enchantments.DEPTH_STRIDER, 1);
            assertEquals(i, cached.getDamageValue());
            assertEquals("fixture", cached.getTag().getCompound("nested").getString("owner"));
            assertEquals(i % 2 == 0 ? 1 : 0, cached.getEnchantmentTags().size());
        }
        ItemStack diamondBoots = new ItemStack(Items.DIAMOND_BOOTS);
        ItemStack diamondCache = LurkerEquipmentCacheIsolation.cacheEntry(
                diamondBoots, EquipmentSlot.FEET, STARE, true, true);
        assertNotSame(diamondBoots, diamondCache);
        assertTrue(ItemStack.matches(diamondBoots, diamondCache));
        // Damageable items acquire Damage:0 during construction. A plain item
        // exercises Minecraft's genuine absent-tag representation.
        ItemStack untagged = new ItemStack(Items.STONE);
        assertNull(untagged.getTag());
        ItemStack replacement = LurkerEquipmentCacheIsolation.cacheEntry(
                untagged, EquipmentSlot.FEET, STARE, true, true);
        assertNotSame(untagged, replacement);
        assertNull(replacement.getTag());
        assertTrue(ItemStack.matches(untagged, replacement));
        assertSame(ItemStack.EMPTY, LurkerEquipmentCacheIsolation.cacheEntry(
                ItemStack.EMPTY, EquipmentSlot.FEET, STARE, true, true));
    }

    @Test
    void unsupportedVersionsOtherEntitiesSlotsAndDedicatedServerRemainUnmodified() {
        ItemStack boots = new ItemStack(Items.IRON_BOOTS);
        assertTrue(LurkerEquipmentMixinPlugin.supports("47.4.29", "3.3.7"));
        assertTrue(LurkerEquipmentMixinPlugin.supports("47.4.32", "3.3.7"));
        assertFalse(LurkerEquipmentMixinPlugin.supports("47.4.33", "3.3.7"));
        assertFalse(LurkerEquipmentMixinPlugin.supports(null, "3.3.7"));
        assertFalse(LurkerEquipmentMixinPlugin.supports("47.4.28", "3.3.7"));
        assertFalse(LurkerEquipmentMixinPlugin.supports("47.4.29", "3.3.8"));
        assertFalse(LurkerEquipmentMixinPlugin.supports("47.4.29", ""));
        assertSame(boots, LurkerEquipmentCacheIsolation.cacheEntry(
                boots, EquipmentSlot.FEET, STARE, true, false));
        assertSame(boots, LurkerEquipmentCacheIsolation.cacheEntry(
                boots, EquipmentSlot.FEET, STARE, false, true));
        assertSame(boots, LurkerEquipmentCacheIsolation.cacheEntry(
                boots, EquipmentSlot.HEAD, STARE, true, true));
        assertSame(boots, LurkerEquipmentCacheIsolation.cacheEntry(
                boots, EquipmentSlot.FEET, "another.Entity", true, true));
    }

    @Test
    void validatesNamedAndSrgSetterSignatures() {
        assertTrue(LurkerEquipmentMixinPlugin.isCacheSetter(
                new MethodNode(0, "setLastArmorItem", SETTER_DESC, null, null)));
        assertTrue(LurkerEquipmentMixinPlugin.isCacheSetter(
                new MethodNode(0, "m_21128_", SETTER_DESC, null, null)));
        assertFalse(LurkerEquipmentMixinPlugin.isCacheSetter(
                new MethodNode(0, "m_21129_", SETTER_DESC, null, null)));
        assertFalse(LurkerEquipmentMixinPlugin.isCacheSetter(
                new MethodNode(0, "setLastArmorItem", "()V", null, null)));
        assertFalse(LurkerEquipmentMixinPlugin.isCacheSetter(
                new MethodNode(Opcodes.ACC_STATIC, "setLastArmorItem", SETTER_DESC, null, null)));
    }

    @Test
    void mappedForgeSetterHasExpectedInstanceArgumentAndCacheWrite() throws Exception {
        ClassNode target = new ClassNode();
        try (var input = getClass().getClassLoader().getResourceAsStream(
                "net/minecraft/world/entity/LivingEntity.class")) {
            assertNotNull(input);
            new ClassReader(input).accept(target, 0);
        }
        assertTrue(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(target));
        var setters = target.methods.stream().filter(LurkerEquipmentMixinPlugin::isCacheSetter).toList();
        assertEquals(1, setters.size());
        MethodNode setter = setters.get(0);
        assertTrue(setter.maxLocals >= 3);
        assertTrue(java.util.Arrays.stream(setter.instructions.toArray())
                .anyMatch(instruction -> instruction instanceof VarInsnNode var
                        && var.getOpcode() == Opcodes.ALOAD && var.var == 2));
        assertTrue(java.util.Arrays.stream(setter.instructions.toArray())
                .anyMatch(instruction -> instruction instanceof org.objectweb.asm.tree.MethodInsnNode call
                        && call.owner.equals("net/minecraft/core/NonNullList")
                        && call.name.equals("set")));
    }

    @Test
    void acceptsVerifiedNamedAndSrgCacheSetterShapes() {
        assertTrue(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(cacheSetterFixture(true)));
        assertTrue(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(cacheSetterFixture(false)));
    }

    @Test
    void loadTargetClassNodeRequestsTransformedBytecodeForModLauncherCompatibility() throws Exception {
        ClassNode namedFixture = cacheSetterFixture(true);
        ClassNode srgFixture = cacheSetterFixture(false);
        IClassBytecodeProvider modLauncherLikeProvider = new IClassBytecodeProvider() {
            @Override
            public ClassNode getClassNode(String name) {
                return namedFixture;
            }

            @Override
            public ClassNode getClassNode(String name, boolean runTransformers) {
                if (!runTransformers) {
                    throw new IllegalArgumentException(
                            "ModLauncher service does not currently support retrieval of untransformed bytecode");
                }
                return "srg.LivingEntity".equals(name) ? srgFixture : namedFixture;
            }
        };

        ClassNode named = LurkerEquipmentMixinPlugin.loadTargetClassNode(
                "net.minecraft.world.entity.LivingEntity", modLauncherLikeProvider);
        assertTrue(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(named));

        ClassNode srg = LurkerEquipmentMixinPlugin.loadTargetClassNode("srg.LivingEntity", modLauncherLikeProvider);
        assertTrue(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(srg));
    }

    @Test
    void loadTargetClassNodeFallsBackToResourceBytesWhenProviderRejectsInspection() throws Exception {
        IClassBytecodeProvider rejectingProvider = new IClassBytecodeProvider() {
            @Override
            public ClassNode getClassNode(String name) {
                throw new IllegalArgumentException("provider unavailable");
            }

            @Override
            public ClassNode getClassNode(String name, boolean runTransformers) {
                throw new IllegalArgumentException("provider unavailable");
            }
        };

        ClassNode loaded = LurkerEquipmentMixinPlugin.loadTargetClassNode(
                "net.minecraft.world.entity.LivingEntity", rejectingProvider);
        assertTrue(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(loaded));
    }

    @Test
    void rejectsMissingAmbiguousOrChangedCacheSetterShapes() {
        assertFalse(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(null));
        ClassNode missing = cacheSetterFixture(true);
        missing.methods.clear();
        assertFalse(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(missing));

        ClassNode duplicate = cacheSetterFixture(true);
        duplicate.methods.add(cacheSetterFixture(false).methods.get(0));
        assertFalse(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(duplicate));

        ClassNode wrongField = cacheSetterFixture(true);
        ((FieldInsnNode) wrongField.methods.get(0).instructions.get(1)).name = "lastHandItemStacks";
        assertFalse(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(wrongField));

        ClassNode wrongArgument = cacheSetterFixture(false);
        ((VarInsnNode) wrongArgument.methods.get(0).instructions.get(4)).var = 3;
        assertFalse(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(wrongArgument));

        ClassNode wrongWrite = cacheSetterFixture(true);
        ((MethodInsnNode) wrongWrite.methods.get(0).instructions.get(5)).name = "add";
        assertFalse(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(wrongWrite));

        ClassNode changedBody = cacheSetterFixture(true);
        changedBody.methods.get(0).instructions.insert(new InsnNode(Opcodes.NOP));
        assertFalse(LurkerEquipmentMixinPlugin.hasExpectedCacheSetter(changedBody));
    }

    private static ClassNode cacheSetterFixture(boolean named) {
        ClassNode target = new ClassNode();
        target.name = "net/minecraft/world/entity/LivingEntity";
        MethodNode setter = new MethodNode(Opcodes.ACC_PRIVATE, named ? "setLastArmorItem" : "m_21128_",
                SETTER_DESC, null, null);
        setter.maxLocals = 3;
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        setter.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, target.name,
                named ? "lastArmorItemStacks" : "f_20947_", "Lnet/minecraft/core/NonNullList;"));
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        setter.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/world/entity/EquipmentSlot",
                named ? "getIndex" : "m_20749_", "()I", false));
        setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        setter.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/core/NonNullList",
                "set", "(ILjava/lang/Object;)Ljava/lang/Object;", false));
        setter.instructions.add(new InsnNode(Opcodes.POP));
        setter.instructions.add(new InsnNode(Opcodes.RETURN));
        target.methods.add(setter);
        return target;
    }
    private static ClientboundSetEquipmentPacket packet(ItemStack stack) {
        return new ClientboundSetEquipmentPacket(24051, List.of(Pair.of(EquipmentSlot.FEET, stack)));
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS), "comparison/mutation rendezvous timed out");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}
