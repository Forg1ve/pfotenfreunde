package de.pfotenfreunde;

import net.minecraftforge.common.ForgeConfigSpec;

/** Client-Einstellungen (config/pfotenfreunde-client.toml). */
public final class ClientConfig {

    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue EIGENE_MODELLE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        EIGENE_MODELLE = b.comment("Eigene Rassen-Modelle verwenden (Kopf, Ohren, Schwanz, Statur je Rasse).",
                        "false = alle Hunde mit dem normalen Wolfsmodell zeichnen.")
                .define("eigene_modelle", true);
        SPEC = b.build();
    }

    private ClientConfig() {
    }
}
