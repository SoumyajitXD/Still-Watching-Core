// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

import java.util.ConcurrentModificationException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EquipmentNbtOwnershipTest {
    @Test
    void comparingLiveListsDetectsStructuralMutationDuringEquality() {
        ListTag live = new ListTag();
        live.add(new CompoundTag() {
            @Override
            public boolean equals(Object other) {
                live.add(new CompoundTag());
                return true;
            }

            @Override
            public int hashCode() {
                return super.hashCode();
            }
        });
        ListTag previous = new ListTag();
        previous.add(new CompoundTag());

        // Deterministic reentrant mutation exercises the same fail-fast check without a thread race.
        assertThrows(ConcurrentModificationException.class,
                () -> withEnchantments(live).equals(withEnchantments(previous)));
    }

    @Test
    void detachedCompoundDoesNotRetainTheLiveEnchantmentList() {
        ListTag enchantments = new ListTag();
        enchantments.add(new CompoundTag());
        CompoundTag live = withEnchantments(enchantments);
        CompoundTag snapshot = live.copy();

        enchantments.add(new CompoundTag());

        assertEquals(1, snapshot.getList("Enchantments", 10).size());
        assertEquals(2, live.getList("Enchantments", 10).size());
        assertNotEquals(snapshot, live);
    }

    private static CompoundTag withEnchantments(ListTag enchantments) {
        CompoundTag stackTag = new CompoundTag();
        stackTag.put("Enchantments", enchantments);
        return stackTag;
    }
}

