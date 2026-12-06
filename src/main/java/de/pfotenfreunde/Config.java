package de.pfotenfreunde;

import net.minecraftforge.common.ForgeConfigSpec;

/** Server-Einstellungen (world/serverconfig/pfotenfreunde-server.toml). */
public final class Config {

    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.ConfigValue<String> WAEHRUNG;
    public static final ForgeConfigSpec.IntValue PREIS_GEWOEHNLICH, PREIS_SELTEN, PREIS_EPISCH, MAX_HUNDE;
    public static final ForgeConfigSpec.BooleanValue ERSTER_GRATIS, ALS_WELPE;
    public static final ForgeConfigSpec.ConfigValue<String> FRISCH_GEZAEHMT;
    public static final ForgeConfigSpec.BooleanValue BESITZER_VERLETZEN, NAMEN_SICHTBAR;
    public static final ForgeConfigSpec.IntValue HUNGER_SEK, LAUNE_SEK;
    public static final ForgeConfigSpec.BooleanValue OPFER_DARF_BERUHIGEN;
    public static final ForgeConfigSpec.IntValue BERUHIGEN_SEK;
    public static final ForgeConfigSpec.IntValue VERTRAG_MAX_PREIS;
    public static final ForgeConfigSpec.IntValue TRAINING_RUNDEN, TRAINING_ENERGIE, TRAINING_COOLDOWN;
    public static final ForgeConfigSpec.IntValue AURA_ENERGIE;
    public static final ForgeConfigSpec.IntValue REITEN_MIN_GEHORSAM;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("adoption");
        WAEHRUNG = b.comment("Bezahlt wird mit diesem Item (z. B. minecraft:emerald, minecraft:diamond)")
                .define("waehrung", "minecraft:emerald");
        PREIS_GEWOEHNLICH = b.defineInRange("preis_gewoehnlich", 4, 0, 4096);
        PREIS_SELTEN = b.defineInRange("preis_selten", 10, 0, 4096);
        PREIS_EPISCH = b.defineInRange("preis_episch", 18, 0, 4096);
        ERSTER_GRATIS = b.define("erster_hund_gratis", true);
        ALS_WELPE = b.comment("Adoptierte Hunde kommen als Welpe (wachsen in ca. 20 Minuten)").define("als_welpe", true);
        MAX_HUNDE = b.comment("0 = unbegrenzt viele Hunde pro Spieler").defineInRange("max_hunde", 0, 0, 1000);
        b.pop();

        FRISCH_GEZAEHMT = b.comment("Was passiert, wenn jemand einen wilden Wolf zähmt?",
                        "anbieten = Chat-Knopf [Ja, Rasse zuweisen] (Standard), automatisch = sofort zufällige Rasse, aus = bleibt Wolf.",
                        "Bereits gezähmte Wölfe werden NIE verändert.")
                .define("frisch_gezaehmte_woelfe", "anbieten");
        BESITZER_VERLETZEN = b.define("besitzer_kann_hund_verletzen", false);
        NAMEN_SICHTBAR = b.comment("Namensschild über dem Hund immer anzeigen").define("namen_immer_sichtbar", false);

        b.push("bedarf");
        HUNGER_SEK = b.defineInRange("hunger_intervall_sekunden", 75, 5, 3600);
        LAUNE_SEK = b.defineInRange("laune_intervall_sekunden", 120, 5, 3600);
        b.pop();

        b.push("beruhigen");
        OPFER_DARF_BERUHIGEN = b.define("angegriffener_darf_beruhigen", true);
        BERUHIGEN_SEK = b.defineInRange("sekunden", 60, 5, 3600);
        b.pop();

        VERTRAG_MAX_PREIS = b.comment("Höchstpreis in Hundeverträgen. 0 = nur kostenlose Verträge.")
                .defineInRange("vertraege_max_preis", 256, 0, 100000);

        b.push("training");
        TRAINING_RUNDEN = b.defineInRange("runden", 5, 3, 20);
        TRAINING_ENERGIE = b.defineInRange("energie_kosten", 12, 0, 100);
        TRAINING_COOLDOWN = b.defineInRange("cooldown_sekunden", 20, 0, 3600);
        b.pop();

        AURA_ENERGIE = b.comment("Energie pro Minute, solange die Aura aktiv ist").defineInRange("aura_energie_pro_minute", 2, 0, 60);
        REITEN_MIN_GEHORSAM = b.comment("Ab welcher Gehorsam-Stufe der Reitmodus geht").defineInRange("reiten_min_gehorsam", 1, 0, 5);
        SPEC = b.build();
    }

    private Config() {
    }
}
