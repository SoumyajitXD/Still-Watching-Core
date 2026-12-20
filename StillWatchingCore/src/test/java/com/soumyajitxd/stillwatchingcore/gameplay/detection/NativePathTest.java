// Copyright 2026 SoumyajitXD
// SPDX-License-Identifier: Apache-2.0
package com.soumyajitxd.stillwatchingcore.gameplay.detection;

import com.soumyajitxd.stillwatchingcore.performance.*;
import com.soumyajitxd.stillwatchingcore.quest.objective.QuestObjectiveType;
import com.soumyajitxd.stillwatchingcore.quest.progression.*;
import com.soumyajitxd.stillwatchingcore.quest.persistence.QuestNbtCodec;
import net.minecraft.core.registries.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.enchantment.Enchantments;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class NativePathTest {
    @BeforeAll static void init() { RegistryFixture.init(); }

    @Test void nativePredicatesAndRebinding() {
        var inv = new Inventory(null);
        assertEquals(41,inv.getContainerSize());
        var sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(Enchantments.SHARPNESS,3);
        inv.setItem(0,sword);
        inv.setItem(1,new ItemStack(Items.IRON_SWORD));
        inv.setItem(2,PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.HEALING));
        inv.setItem(3,PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER));
        inv.setItem(39,new ItemStack(Items.IRON_HELMET));
        inv.setItem(40,new ItemStack(Items.STONE,7));
        var tag = TagKey.create(Registries.ITEM,ResourceLocation.tryParse("fixture:rocks"));
        var registry = BuiltInRegistries.ITEM;
        registry.bindTags(Map.of(tag,List.of(Items.STONE.builtInRegistryHolder())));
        var counts = new NativeObjectiveEvaluator.InventoryCounts(inv);
        for (String filter : List.of("\"item\":\"minecraft:iron_sword\",\"min_enchant_level\":3",
                "\"potion\":\"minecraft:healing\"","\"item\":\"minecraft:iron_helmet\"",
                "\"item_tag\":\"fixture:rocks\"")) {
            var objective = QualificationFixture.quest("probe","",filter,64).objectives().get(0);
            long expected = filter.contains("rocks") ? 7 : 1;
            assertEquals(expected,counts.count(objective));
            assertEquals(expected,NativeObjectiveEvaluator.countMatchingInventoryItems(inv,objective));
            assertEquals(expected,counts.count(objective));
        }
        registry.bindTags(Map.of(tag,List.of(Items.IRON_SWORD.builtInRegistryHolder())));
        CacheLifecycleRegistry.invalidateAll("offline reload");
        var tagged = QualificationFixture.quest("probe","","\"item_tag\":\"fixture:rocks\"",64).objectives().get(0);
        assertEquals(2,new NativeObjectiveEvaluator.InventoryCounts(inv).count(tagged));
        registry.resetTags();
    }

    @Test void finalSlotStateAndCascade() {
        var snapshot = QualificationFixture.snapshot(1);
        var data = new PlayerQuestData(UUID.randomUUID());
        var inv = new Inventory(null);
        var refs = snapshot.objectivesOfType(QuestObjectiveType.INVENTORY_COUNT);
        var id = snapshot.quests().get(0).id();
        for (int n : new int[]{5,3,3,7,8,1,12}) {
            // Gain and loss before evaluation, split main/offhand and vary NBT.
            inv.setItem(0,new ItemStack(Items.STONE,n+8));
            inv.getItem(0).shrink(8);
            inv.setItem(40,inv.getItem(0).split(n/2));
            inv.getItem(0).getOrCreateTag().putInt("fixture",n);
            var summary = new NativeObjectiveEvaluator.InventoryCounts(inv);
            var delta = new ProgressDelta();
            NativeObjectiveEvaluator.evaluateStateCandidates(snapshot,data,refs,(q,o)->summary.count(o),delta);
            if (!data.getRecord(id).isCompleted()) assertEquals(n,data.getRecord(id).getObjectiveProgress("obj"));
            assertEquals(n, data.getRecord(snapshot.quests().get(2).id()).getObjectiveProgress("obj"));
            if (n==8) {
                assertEquals(2,delta.getNewlyCompletedQuests().size());
                assertTrue(data.getRecord(snapshot.quests().get(1).id()).isCompleted());
            }
            inv.getItem(0).grow(inv.getItem(40).getCount());
            inv.setItem(40,ItemStack.EMPTY);
            assertEquals(n,new NativeObjectiveEvaluator.InventoryCounts(inv).count(snapshot.quests().get(2).objectives().get(0)));
        }
        var restored = QuestNbtCodec.loadPlayer(data.getPlayerId(),QuestNbtCodec.savePlayer(data));
        assertTrue(restored.getRecord(id).isCompleted());
    }
}
