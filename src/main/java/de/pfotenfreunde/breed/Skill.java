package de.pfotenfreunde.breed;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/** Trainierbare Fähigkeiten eines Hundes. */
public enum Skill {
    GEHORSAM("Gehorsam", "#7FD1FF", "minecraft:lead",
            "Grundlage für alles. Hohe Stufen erhöhen das",
            "Maximum der anderen Fähigkeiten und schalten",
            "Bleib (Lv1) und die Pfeife (Lv2) frei."),
    BEI_FUSS("Bei Fuß", "#9CFF8A", "minecraft:leather_boots",
            "Dein Hund läuft schneller und bleibt",
            "zuverlässig an deiner Seite.",
            "+6% Laufgeschwindigkeit pro Stufe."),
    APPORTIEREN("Apportieren", "#FFD36B", "minecraft:slime_ball",
            "Holt den geworfenen Ball zurück. Ab Lv1",
            "sammelt er auch Beute in deiner Nähe ein.",
            "Reichweite +2 Blöcke pro Stufe."),
    BEWACHEN("Bewachen", "#FF8A8A", "minecraft:shield",
            "Im Wachmodus bleibt er an seinem Platz",
            "und greift Monster in der Nähe an.",
            "Radius 6 + 2 Blöcke pro Stufe."),
    KAMPF("Kampf", "#FF5E5E", "minecraft:iron_sword",
            "Mehr Biss im Kampf.",
            "+1 Angriffsschaden pro Stufe,",
            "ab Lv4 zusätzlicher Rückstoß."),
    SPUERNASE("Spürnase", "#C59BFF", "minecraft:spyglass",
            "Schnüffeln lässt Monster aufleuchten.",
            "Ab Lv3 wittert er Erze in der Nähe,",
            "ab Lv5 sogar Diamanten und Antiken Schrott."),
    KUNSTSTUECKE("Kunststücke", "#FF9DE2", "minecraft:cake",
            "Jede Stufe schaltet ein neues Kunststück",
            "frei: Pfote, Rolle, Sprung, Tanz, Salto.",
            "Kunststücke machen deinen Hund glücklich."),
    ROBUSTHEIT("Robustheit", "#FFB36B", "minecraft:golden_apple",
            "Mehr Lebenspunkte, schnellere Heilung und",
            "mehr Rüstungspunkte (+3 pro Stufe).",
            "+4 Lebenspunkte pro Stufe."),
    ELIXIERE("Elixiere", "#6FE3D2", "minecraft:brewing_stand",
            "Schaltet Trank-Effekte für deinen Hund frei.",
            "Platz 2: Elixiere Lv2 + Hund Lv8",
            "Platz 3: Elixiere Lv4 + Hund Lv18 · Platz 4: Lv5 + Lv30"),
    AURA("Aura", "#B08CFF", "minecraft:sculk_shrieker",
            "Im Aura-Modus wagen sich Monster nicht näher",
            "als 20 Blöcke an deinen Hund heran.",
            "Jede Stufe vertreibt weitere Monsterarten.");

    public static final int MAX_LEVEL = 5;
    /** Gesamt-XP, die für Stufe 1..5 benötigt werden. */
    private static final int[] THRESHOLDS = {0, 60, 160, 320, 560, 900};

    public final String displayName;
    public final String color;
    private final String iconId;
    public final String[] description;

    Skill(String displayName, String color, String iconId, String... description) {
        this.displayName = displayName;
        this.color = color;
        this.iconId = iconId;
        this.description = description;
    }

    /** Icon-Item (erst zur Laufzeit auflösen, nicht beim Mod-Start). */
    public Item icon() {
        return BuiltInRegistries.ITEM.get(new ResourceLocation(iconId));
    }

    public static int levelFor(int xp) {
        int level = 0;
        for (int i = 1; i < THRESHOLDS.length; i++) if (xp >= THRESHOLDS[i]) level = i;
        return level;
    }

    public static int xpForLevel(int level) {
        return THRESHOLDS[Math.max(0, Math.min(MAX_LEVEL, level))];
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
