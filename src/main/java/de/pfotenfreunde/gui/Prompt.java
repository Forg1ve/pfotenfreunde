package de.pfotenfreunde.gui;

import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Texteingabe über den Chat (Forge-Clients haben keine Server-Dialoge):
 * Die nächste Chat-Nachricht des Spielers wird abgefangen und an den Empfänger übergeben.
 */
public final class Prompt {

    private record Pending(Consumer<String> handler, long until) {
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    private Prompt() {
    }

    public static void ask(ServerPlayer player, String question, Consumer<String> handler) {
        player.closeContainer();
        PENDING.put(player.getUUID(), new Pending(handler, System.currentTimeMillis() + 120_000));
        Ui.send(player, question);
        Ui.send(player, "<dark_gray>Schreib die Antwort in den Chat (wird nicht öffentlich gesendet). <white>abbrechen</white> = abbrechen");
    }

    /** @return true, wenn die Nachricht eine Antwort war (dann nicht im Chat zeigen) */
    public static boolean onChat(ServerPlayer player, String message) {
        Pending p = PENDING.remove(player.getUUID());
        if (p == null) return false;
        if (p.until < System.currentTimeMillis()) return false;
        String text = message.strip();
        if (text.equalsIgnoreCase("abbrechen") || text.equalsIgnoreCase("cancel")) {
            Fx.later(1, () -> Ui.send(player, "Abgebrochen."));
            return true;
        }
        // Chat-Ereignisse kommen evtl. nicht auf dem Server-Thread an
        player.server.execute(() -> p.handler.accept(text));
        return true;
    }

    public static void forget(UUID player) {
        PENDING.remove(player);
    }
}
