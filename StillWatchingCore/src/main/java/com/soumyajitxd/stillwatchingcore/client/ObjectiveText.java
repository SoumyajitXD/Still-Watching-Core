/*
 * Copyright 2026 SoumyajitXD
 * SPDX-License-Identifier: Apache-2.0
 */

package com.soumyajitxd.stillwatchingcore.client;

import com.soumyajitxd.stillwatchingcore.quest.definition.ObjectiveDefinition;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/** Shared display text for the Archive and the tracked objective overlay. */
public final class ObjectiveText {
    private static final Pattern KEY = Pattern.compile("[a-z0-9_-]+(?:[.][a-z0-9_-]+)+");
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z0-9_./-]+:[a-z0-9_./-]+");

    private ObjectiveText() {}

    public static String describe(ObjectiveDefinition objective) {
        String custom = objective.label().trim();
        if (KEY.matcher(custom).matches()) {
            String translated = Language.getInstance().getOrDefault(custom, "");
            if (usable(translated, objective.id())) return translated;
        } else if (usable(custom, objective.id())) {
            return custom;
        }
        return fromSemantics(objective);
    }

    private static boolean usable(String label, String id) {
        return !label.isBlank() && !label.equalsIgnoreCase(id)
                && !label.matches("(?i)o[0-9]+|[a-z0-9]+(?:_[a-z0-9]+)+")
                && !KEY.matcher(label).matches() && !IDENTIFIER.matcher(label).find();
    }

    public static String fromSemantics(ObjectiveDefinition objective) {
        long target = objective.target();
        String restrictions = (objective.dimension() != null
                ? " in " + dimension(objective.dimension()) : "")
                + (objective.nightOnly() ? " at night" : "");
        return switch (objective.type().getPath()) {
            case "inventory_count" -> itemQuantity("Possess", objective) + restrictions;
            case "craft_item" -> itemQuantity("Craft", objective) + restrictions;
            case "smelt_item" -> itemQuantity("Smelt", objective) + restrictions;
            case "equipment" -> equipment(objective);
            case "kill_entity" -> quantity("Defeat", target, entity(objective)) + restrictions;
            case "visit_dimension" -> "Visit " + dimension(objective.dimension());
            case "advancement" -> "Earn the " + advancement(objective.advancement()) + " advancement";
            case "place_block" -> quantity("Place", target, block(objective)) + restrictions;
            case "break_block" -> quantity("Break", target, block(objective)) + restrictions;
            case "interact_action" -> interaction(objective) + restrictions;
            case "survive" -> "Survive for " + (target % 20 == 0
                    ? target / 20 + (target == 20 ? " second" : " seconds") : target + " game ticks") + restrictions;
            default -> "Complete the required objective";
        };
    }

    private static String itemQuantity(String action, ObjectiveDefinition objective) {
        String subject = item(objective);
        if (objective.potion() == null) return quantity(action, objective.target(), subject);
        return quantity(action, objective.target(), subject) + " of " + name(objective.potion());
    }

    private static String item(ObjectiveDefinition objective) {
        String result = selection(objective.item(), objective.items(), objective.itemTag(),
                objective.minEnchantLevel() > 0 ? "enchanted item" : "item");
        if (objective.minEnchantLevel() > 0) {
            result += " (minimum enchantment level " + objective.minEnchantLevel() + ")";
        }
        return result;
    }

    private static String entity(ObjectiveDefinition objective) {
        if (objective.hostilePolicy()) return "qualifying hostile mob";
        return selection(objective.entity(), objective.entities(), objective.entityTag(), "creature");
    }

    private static String block(ObjectiveDefinition objective) {
        return selection(objective.block(), List.of(), objective.blockTag(), "block");
    }

    private static String selection(ResourceLocation exact, List<ResourceLocation> options,
                                    ResourceLocation tag, String fallback) {
        List<String> names = new ArrayList<>(options.size() + 2);
        if (exact != null) names.add(name(exact));
        options.stream().filter(value -> !Objects.equals(value, exact)).map(ObjectiveText::name).forEach(names::add);
        if (tag != null) names.add("from the " + name(tag) + " group");
        return names.isEmpty() ? fallback : String.join(" or ", names);
    }

    private static String equipment(ObjectiveDefinition objective) {
        if (!objective.equipmentSlots().isEmpty()) {
            List<String> pieces = objective.equipmentSlots().entrySet().stream()
                    .sorted(java.util.Map.Entry.comparingByKey())
                    .map(entry -> name(entry.getValue()) + " (" + slot(entry.getKey()) + ")").toList();
            return "Equip all of these: " + String.join(", ", pieces);
        }
        return "Equip " + item(objective) + " (" + slot(objective.slot()) + ")";
    }

    private static String slot(String value) {
        if (value == null) return "equipment";
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "mainhand" -> "main hand";
            case "offhand" -> "off hand";
            case "any_armor" -> "any armor slot";
            default -> value.toLowerCase(Locale.ROOT).replace('_', ' ');
        };
    }

    private static String interaction(ObjectiveDefinition objective) {
        String action = switch (Objects.toString(objective.action(), "")) {
            case "anvil_use" -> "Repair or combine an item on an anvil";
            case "villager_trade" -> "Trade with a villager";
            case "sleep_in_bed" -> "Go to sleep in a bed";
            case "block_interact" -> "Interact with " + block(objective);
            default -> "Perform the required interaction";
        };
        return objective.target() == 1 ? action : action + " (" + objective.target() + " times)";
    }

    private static String dimension(ResourceLocation id) {
        if (id == null) return "the required dimension";
        if (id.getNamespace().equals("minecraft")) {
            return switch (id.getPath()) {
                case "overworld" -> "the Overworld";
                case "the_nether" -> "the Nether";
                case "the_end" -> "the End";
                default -> name(id);
            };
        }
        return name(id);
    }

    private static String advancement(ResourceLocation id) {
        if (id != null && id.getNamespace().equals("minecraft")) {
            String translated = Language.getInstance().getOrDefault(
                    "advancements." + id.getPath().replace('/', '.') + ".title", "");
            if (!translated.isBlank()) return translated;
        }
        return id == null ? "required" : name(id);
    }

    private static String name(ResourceLocation id) {
        String path = id.getPath();
        return path.substring(path.lastIndexOf('/') + 1).replace('_', ' ').replace('-', ' ');
    }

    private static String quantity(String action, long count, String subject) {
        if (subject.startsWith("from the ")) return action + " " + count + " " + subject;
        if (count == 1 || subject.contains(" or ")) return action + " " + count + " " + subject;
        String suffix = "";
        int qualifier = subject.indexOf(" (");
        if (qualifier >= 0) {
            suffix = subject.substring(qualifier);
            subject = subject.substring(0, qualifier);
        }
        // Common uncountable vanilla materials and stacks whose resource names are already plural.
        if (subject.endsWith("s") && !subject.endsWith("ss") || subject.endsWith("ice")
                || subject.endsWith("ore") || subject.endsWith("debris") || subject.endsWith("sand")
                || subject.endsWith("wool") || subject.endsWith("bread") || subject.endsWith("glass")
                || subject.endsWith("fish") || subject.endsWith("redstone") || subject.endsWith("quartz")
                || subject.endsWith("coal") || subject.endsWith("cobblestone") || subject.endsWith("scrap")
                || subject.endsWith("powder") || subject.endsWith("string") || subject.endsWith("wheat")) {
            return action + " " + count + " " + subject + suffix;
        }
        if (subject.endsWith("ch") || subject.endsWith("sh") || subject.endsWith("x") || subject.endsWith("s")) {
            return action + " " + count + " " + subject + "es" + suffix;
        }
        return action + " " + count + " " + subject + "s" + suffix;
    }
}

