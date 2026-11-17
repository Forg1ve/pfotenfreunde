package de.pfotenfreunde.gui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Kleine Helfer für Texte und Menü-Items. */
@SuppressWarnings("UnstableApiUsage")
public final class Ui {

    public static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String PREFIX = "<gradient:#FFB35C:#FF7AA8><b>Pfotenfreunde</b></gradient> <dark_gray>»</dark_gray> ";

    private Ui() {
    }

    public static Component mm(String text) {
        return MM.deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static Component msg(String text) {
        return MM.deserialize(PREFIX + "<gray>" + text);
    }

    public static String esc(String raw) {
        return MM.escapeTags(raw == null ? "" : raw);
    }

    /** Fortschrittsbalken aus Blöcken. */
    public static String bar(double value, double max, int length, String color) {
        int filled = (int) Math.round(Math.max(0, Math.min(1, value / max)) * length);
        return "<" + color + ">" + "▮".repeat(filled) + "</" + color + "><dark_gray>" + "▮".repeat(length - filled) + "</dark_gray>";
    }

    public static String statColor(int value) {
        if (value >= 70) return "#7CFF7A";
        if (value >= 35) return "#FFD25E";
        return "#FF6B6B";
    }

    public static String stars(int filled, int max) {
        return "<gold>" + "★".repeat(filled) + "</gold><dark_gray>" + "★".repeat(max - filled) + "</dark_gray>";
    }

    public static ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = ItemStack.of(material);
        stack.setData(DataComponentTypes.ITEM_NAME, mm(name));
        if (lore != null && !lore.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String l : lore) lines.add(mm(l));
            stack.setData(DataComponentTypes.LORE, ItemLore.lore(lines));
        }
        stack.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay()
                .addHiddenComponents(DataComponentTypes.ATTRIBUTE_MODIFIERS, DataComponentTypes.POTION_CONTENTS)
                .build());
        return stack;
    }

    public static ItemStack item(Material material, String name, String... lore) {
        return item(material, name, List.of(lore));
    }

    /** Item mit eigenem Modell aus dem Ressourcenpaket. */
    public static ItemStack modelItem(Material fallback, String model, String name, List<String> lore) {
        ItemStack stack = item(fallback, name, lore);
        stack.setData(DataComponentTypes.ITEM_MODEL, Key.key("pfotenfreunde", model));
        return stack;
    }

    public static ItemStack glow(ItemStack stack) {
        stack.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    public static ItemStack filler(Material material) {
        ItemStack stack = ItemStack.of(material);
        stack.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        return stack;
    }
}
