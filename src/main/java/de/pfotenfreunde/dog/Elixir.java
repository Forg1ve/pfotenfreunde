package de.pfotenfreunde.dog;

import org.bukkit.Material;
import org.bukkit.potion.PotionEffectType;

import java.util.Locale;

/** Trank-Effekte, die ein Hund dauerhaft tragen kann (Anzahl begrenzt durch die Effekt-Plätze). */
public enum Elixir {
    FEUERRESISTENZ("Feuerresistenz", "#FF9A3C", Material.MAGMA_CREAM, PotionEffectType.FIRE_RESISTANCE, "Lava und Feuer schaden ihm nicht."),
    REGENERATION("Regeneration", "#FF7AB8", Material.GHAST_TEAR, PotionEffectType.REGENERATION, "Heilt ständig Lebenspunkte nach."),
    STAERKE("Stärke", "#E2483C", Material.BLAZE_POWDER, PotionEffectType.STRENGTH, "Beißt deutlich fester zu."),
    SCHNELLIGKEIT("Schnelligkeit", "#7FD6FF", Material.SUGAR, PotionEffectType.SPEED, "Läuft schneller."),
    RESISTENZ("Resistenz", "#A9B4C2", Material.IRON_CHESTPLATE, PotionEffectType.RESISTANCE, "Nimmt weniger Schaden."),
    WASSERATMUNG("Wasseratmung", "#3F8CE0", Material.PUFFERFISH, PotionEffectType.WATER_BREATHING, "Kann unter Wasser atmen."),
    SPRUNGKRAFT("Sprungkraft", "#9CFF8A", Material.RABBIT_FOOT, PotionEffectType.JUMP_BOOST, "Springt höher."),
    SANFTER_FALL("Sanfter Fall", "#F2F0E6", Material.PHANTOM_MEMBRANE, PotionEffectType.SLOW_FALLING, "Nimmt keinen Fallschaden.");

    public final String displayName;
    public final String color;
    public final Material icon;
    public final PotionEffectType type;
    public final String description;

    Elixir(String displayName, String color, Material icon, PotionEffectType type, String description) {
        this.displayName = displayName;
        this.color = color;
        this.icon = icon;
        this.type = type;
        this.description = description;
    }

    public static Elixir byName(String name) {
        if (name == null || name.isBlank()) return null;
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
