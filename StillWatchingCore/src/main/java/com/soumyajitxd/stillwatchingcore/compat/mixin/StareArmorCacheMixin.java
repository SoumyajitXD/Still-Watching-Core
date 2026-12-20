// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.compat.mixin;

import com.soumyajitxd.stillwatchingcore.compat.equipment.LurkerEquipmentCacheIsolation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class StareArmorCacheMixin {
    @ModifyVariable(method = "setLastArmorItem(Lnet/minecraft/world/entity/EquipmentSlot;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), argsOnly = true, index = 2, require = 0)
    private ItemStack stillwatchingcore$detachStareArmorCache(ItemStack packetStack, EquipmentSlot slot) {
        return LurkerEquipmentCacheIsolation.prepareCacheEntry((LivingEntity) (Object) this, slot, packetStack);
    }
}
