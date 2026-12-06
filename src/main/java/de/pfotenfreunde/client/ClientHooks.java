package de.pfotenfreunde.client;

import net.minecraft.client.Minecraft;

/**
 * Zugriffe auf Client-Klassen. Wird nur auf dem Client aufgerufen (vom Hund beim Reiten),
 * die Klasse wird auf dem Server nie geladen.
 */
public final class ClientHooks {

    private ClientHooks() {
    }

    public static boolean sprintDown() {
        Minecraft mc = Minecraft.getInstance();
        return mc.options.keySprint.isDown() || mc.player != null && mc.player.isSprinting();
    }

    public static boolean jumpDown() {
        Minecraft mc = Minecraft.getInstance();
        return mc.options.keyJump.isDown();
    }
}
