package de.pfotenfreunde.dog;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Locale;
import java.util.function.Supplier;

/** Trank-Effekte, die ein Hund dauerhaft tragen kann (Anzahl begrenzt durch die Effekt-Plätze). */
public enum Elixir {
    FEUERRESISTENZ("Feuerresistenz", "#FF9A3C", () -> Items.MAGMA_CREAM, () -> MobEffects.FIRE_RESISTANCE, "Lava und Feuer schaden ihm nicht."),
    REGENERATION("Regeneration", "#FF7AB8", () -> Items.GHAST_TEAR, () -> MobEffects.REGENERATION, "Heilt ständig Lebenspunkte nach."),
    STAERKE("Stärke", "#E2483C", () -> Items.BLAZE_POWDER, () -> MobEffects.DAMAGE_BOOST, "Beißt deutlich fester zu."),
    SCHNELLIGKEIT("Schnelligkeit", "#7FD6FF", () -> Items.SUGAR, () -> MobEffects.MOVEMENT_SPEED, "Läuft schneller."),
    RESISTENZ("Resistenz", "#A9B4C2", () -> Items.IRON_CHESTPLATE, () -> MobEffects.DAMAGE_RESISTANCE, "Nimmt weniger Schaden."),
    WASSERATMUNG("Wasseratmung", "#3F8CE0", () -> Items.PUFFERFISH, () -> MobEffects.WATER_BREATHING, "Kann unter Wasser atmen."),
    SPRUNGKRAFT("Sprungkraft", "#9CFF8A", () -> Items.RABBIT_FOOT, () -> MobEffects.JUMP, "Springt höher."),
    SANFTER_FALL("Sanfter Fall", "#F2F0E6", () -> Items.PHANTOM_MEMBRANE, () -> MobEffects.SLOW_FALLING, "Nimmt keinen Fallschaden.");

    public final String displayName;
    public final String color;
    private final Supplier<Item> icon;
    private final Supplier<MobEffect> type;
    public final String description;

    Elixir(String displayName, String color, Supplier<Item> icon, Supplier<MobEffect> type, String description) {
        this.displayName = displayName;
        this.color = color;
        this.icon = icon;
        this.type = type;
        this.description = description;
    }

    public Item icon() {
        return icon.get();
    }

    public MobEffect type() {
        return type.get();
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
