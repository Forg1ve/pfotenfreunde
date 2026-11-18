package de.pfotenfreunde.breed;

import org.bukkit.Material;

/** Trainierbare Fähigkeiten eines Hundes. */
public enum Skill {
    GEHORSAM("Gehorsam", "#7FD1FF", Material.LEAD,
            "Grundlage für alles. Hohe Stufen erhöhen das",
            "Maximum der anderen Fähigkeiten und schalten",
            "Bleib (Lv1) und die Pfeife (Lv2) frei."),
    BEI_FUSS("Bei Fuß", "#9CFF8A", Material.LEATHER_BOOTS,
            "Dein Hund läuft schneller und bleibt",
            "zuverlässig an deiner Seite.",
            "+6% Laufgeschwindigkeit pro Stufe."),
    APPORTIEREN("Apportieren", "#FFD36B", Material.SLIME_BALL,
            "Holt den geworfenen Ball zurück. Ab Lv1",
            "sammelt er auch Beute in deiner Nähe ein.",
            "Reichweite +2 Blöcke pro Stufe."),
    BEWACHEN("Bewachen", "#FF8A8A", Material.SHIELD,
            "Im Wachmodus bleibt er an seinem Platz",
            "und greift Monster in der Nähe an.",
            "Radius 6 + 2 Blöcke pro Stufe."),
    KAMPF("Kampf", "#FF5E5E", Material.IRON_SWORD,
            "Mehr Biss im Kampf.",
            "+1 Angriffsschaden pro Stufe,",
            "ab Lv4 zusätzlicher Rückstoß."),
    SPUERNASE("Spürnase", "#C59BFF", Material.SPYGLASS,
            "Schnüffeln lässt Monster aufleuchten.",
            "Ab Lv3 wittert er Erze in der Nähe,",
            "ab Lv5 sogar Diamanten und Antiken Schrott."),
    KUNSTSTUECKE("Kunststücke", "#FF9DE2", Material.CAKE,
            "Jede Stufe schaltet ein neues Kunststück",
            "frei: Pfote, Rolle, Sprung, Tanz, Salto.",
            "Kunststücke machen deinen Hund glücklich."),
    ROBUSTHEIT("Robustheit", "#FFB36B", Material.GOLDEN_APPLE,
            "Mehr Lebenspunkte, schnellere Heilung und",
            "mehr Rüstungspunkte (+3 pro Stufe).",
            "+4 Lebenspunkte pro Stufe."),
    ELIXIERE("Elixiere", "#6FE3D2", Material.BREWING_STAND,
            "Schaltet Trank-Effekte für deinen Hund frei.",
            "Platz 2: Elixiere Lv2 + Hund Lv8",
            "Platz 3: Elixiere Lv4 + Hund Lv18 · Platz 4: Lv5 + Lv30"),
    AURA("Aura", "#B08CFF", Material.SCULK_SHRIEKER,
            "Im Aura-Modus wagen sich Monster nicht näher",
            "als 20 Blöcke an deinen Hund heran.",
            "Jede Stufe vertreibt weitere Monsterarten.");

    public static final int MAX_LEVEL = 5;
    /** Gesamt-XP, die für Stufe 1..5 benötigt werden. */
    private static final int[] THRESHOLDS = {0, 60, 160, 320, 560, 900};

    public final String displayName;
    public final String color;
    public final Material icon;
    public final String[] description;

    Skill(String displayName, String color, Material icon, String... description) {
        this.displayName = displayName;
        this.color = color;
        this.icon = icon;
        this.description = description;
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
