package de.pfotenfreunde.util;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;

/**
 * Texte und Menü-Items. Versteht eine kleine MiniMessage-Teilmenge, damit die Texte aus dem
 * Paper-Plugin 1:1 übernommen werden können: &lt;#RRGGBB&gt;, Farbnamen, &lt;b&gt;, &lt;i&gt;,
 * &lt;gradient:#A:#B&gt; und schließende Tags.
 */
public final class Ui {

    public static final String PREFIX = "<gradient:#FFB35C:#FF7AA8><b>Pfotenfreunde</b></gradient> <dark_gray>»</dark_gray> ";

    private static final Map<String, Integer> NAMED = Map.ofEntries(
            Map.entry("black", 0x000000), Map.entry("dark_blue", 0x0000AA), Map.entry("dark_green", 0x00AA00),
            Map.entry("dark_aqua", 0x00AAAA), Map.entry("dark_red", 0xAA0000), Map.entry("dark_purple", 0xAA00AA),
            Map.entry("gold", 0xFFAA00), Map.entry("gray", 0xAAAAAA), Map.entry("dark_gray", 0x555555),
            Map.entry("blue", 0x5555FF), Map.entry("green", 0x55FF55), Map.entry("aqua", 0x55FFFF),
            Map.entry("red", 0xFF5555), Map.entry("light_purple", 0xFF55FF), Map.entry("yellow", 0xFFFF55),
            Map.entry("white", 0xFFFFFF));

    private Ui() {
    }

    // ------------------------------------------------------------------ Text

    public static MutableComponent mm(String text) {
        MutableComponent root = Component.empty().withStyle(Style.EMPTY.withItalic(false));
        Deque<Style> stack = new ArrayDeque<>();
        Style style = Style.EMPTY;
        StringBuilder buf = new StringBuilder();
        int[] gradient = null;
        StringBuilder gradBuf = null;
        Style gradStyle = null;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\' && i + 1 < text.length()) {
                (gradBuf != null ? gradBuf : buf).append(text.charAt(i + 1));
                i += 2;
                continue;
            }
            if (c == '<') {
                int end = text.indexOf('>', i);
                if (end > i) {
                    String tag = text.substring(i + 1, end);
                    if (tag.startsWith("gradient:")) {
                        flush(root, buf, style);
                        String[] parts = tag.substring(9).split(":");
                        gradient = new int[]{hex(parts[0]), parts.length > 1 ? hex(parts[1]) : hex(parts[0])};
                        gradBuf = new StringBuilder();
                        gradStyle = style;
                        i = end + 1;
                        continue;
                    }
                    if (tag.equals("/gradient") && gradBuf != null) {
                        String g = gradBuf.toString();
                        int n = Math.max(1, g.codePointCount(0, g.length()) - 1);
                        int k = 0;
                        for (int off = 0; off < g.length(); ) {
                            int cp = g.codePointAt(off);
                            float t = Math.min(1f, k / (float) n);
                            root.append(Component.literal(new String(Character.toChars(cp)))
                                    .withStyle(gradStyle.withColor(TextColor.fromRgb(lerp(gradient[0], gradient[1], t)))));
                            off += Character.charCount(cp);
                            k++;
                        }
                        gradBuf = null;
                        gradient = null;
                        i = end + 1;
                        continue;
                    }
                    Style next = apply(style, tag);
                    if (next != null) {
                        if (gradBuf == null) flush(root, buf, style);
                        if (tag.startsWith("/")) {
                            style = stack.isEmpty() ? Style.EMPTY : stack.pop();
                        } else {
                            stack.push(style);
                            style = next;
                        }
                        if (gradBuf != null) gradStyle = style;
                        i = end + 1;
                        continue;
                    }
                }
            }
            (gradBuf != null ? gradBuf : buf).append(c);
            i++;
        }
        flush(root, buf, style);
        return root;
    }

    private static void flush(MutableComponent root, StringBuilder buf, Style style) {
        if (buf.length() == 0) return;
        root.append(Component.literal(buf.toString()).withStyle(style));
        buf.setLength(0);
    }

    /** @return neuer Stil, oder null wenn der Tag unbekannt ist (dann wird er als Text ausgegeben) */
    private static Style apply(Style style, String tag) {
        if (tag.startsWith("/")) {
            String t = tag.substring(1);
            return t.startsWith("#") || NAMED.containsKey(t) || t.equals("b") || t.equals("i") || t.equals("bold")
                    || t.equals("italic") || t.equals("u") ? style : null;
        }
        if (tag.startsWith("#") && tag.length() == 7) return style.withColor(TextColor.fromRgb(hex(tag)));
        Integer named = NAMED.get(tag);
        if (named != null) return style.withColor(TextColor.fromRgb(named));
        return switch (tag) {
            case "b", "bold" -> style.withBold(true);
            case "i", "italic" -> style.withItalic(true);
            case "u" -> style.withUnderlined(true);
            default -> null;
        };
    }

    private static int hex(String s) {
        try {
            return Integer.parseInt(s.replace("#", ""), 16);
        } catch (NumberFormatException e) {
            return 0xFFFFFF;
        }
    }

    private static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    public static MutableComponent msg(String text) {
        return mm(PREFIX + "<gray>" + text);
    }

    /** Spielertext so maskieren, dass er nicht als Tag gelesen wird. */
    public static String esc(String raw) {
        return raw == null ? "" : raw.replace("\\", "\\\\").replace("<", "\\<");
    }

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
        return "<gold>" + "★".repeat(Math.max(0, filled)) + "</gold><dark_gray>" + "★".repeat(Math.max(0, max - filled)) + "</dark_gray>";
    }

    // ------------------------------------------------------------------ An Spieler senden

    public static void send(ServerPlayer p, String text) {
        p.sendSystemMessage(msg(text));
    }

    public static void bar(ServerPlayer p, String text) {
        p.displayClientMessage(mm(text), true);
    }

    public static void title(ServerPlayer p, String title, String sub, int in, int stay, int out) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        p.connection.send(new ClientboundSetSubtitleTextPacket(mm(sub)));
        p.connection.send(new ClientboundSetTitleTextPacket(mm(title)));
    }

    // ------------------------------------------------------------------ Items

    public static ItemStack item(Item item, String name, List<String> lore) {
        ItemStack stack = new ItemStack(item);
        name(stack, name, lore);
        stack.getOrCreateTag().putInt("HideFlags", 127);
        return stack;
    }

    public static ItemStack item(Item item, String name, String... lore) {
        return item(item, name, List.of(lore));
    }

    /** Setzt Namen und Beschreibung eines Items. */
    public static ItemStack name(ItemStack stack, String name, List<String> lore) {
        stack.setHoverName(mm(name));
        if (lore != null && !lore.isEmpty()) {
            CompoundTag display = stack.getOrCreateTagElement("display");
            ListTag list = new ListTag();
            for (String l : lore) list.add(StringTag.valueOf(Component.Serializer.toJson(mm(l))));
            display.put("Lore", list);
        }
        return stack;
    }

    public static ItemStack glow(ItemStack stack) {
        CompoundTag tag = stack.getOrCreateTag();
        if (!tag.contains("Enchantments")) {
            ListTag ench = new ListTag();
            CompoundTag e = new CompoundTag();
            e.putString("id", "minecraft:unbreaking");
            e.putShort("lvl", (short) 1);
            ench.add(e);
            tag.put("Enchantments", ench);
        }
        tag.putInt("HideFlags", 127);
        return stack;
    }

    public static ItemStack filler(Item pane) {
        ItemStack stack = new ItemStack(pane);
        stack.setHoverName(Component.literal(" "));
        return stack;
    }

    public static ItemStack filler() {
        return filler(Items.GRAY_STAINED_GLASS_PANE);
    }

    public static ChatFormatting none() {
        return ChatFormatting.RESET;
    }
}
