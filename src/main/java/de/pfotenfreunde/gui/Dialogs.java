package de.pfotenfreunde.gui;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.dog.DogData;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;

import java.time.Duration;
import java.util.List;

/** Native Minecraft-Dialoge (Umbenennen, Freilassen bestätigen). */
@SuppressWarnings("UnstableApiUsage")
public final class Dialogs {

    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder()
            .uses(1).lifetime(Duration.ofMinutes(5)).build();

    private Dialogs() {
    }

    /** Maximale Namenslänge (lang genug für "Holländischer Schäferhund"). */
    public static final int NAME_MAX = 32;

    public static void rename(Pfotenfreunde plugin, Player player, Wolf wolf) {
        DogData d = new DogData(wolf);
        Dialog dialog = Dialog.create(f -> f.empty()
                .base(DialogBase.builder(Ui.mm("<gradient:#FFB35C:#FF7AA8><b>Wie soll dein Hund heißen?"))
                        .body(List.of(DialogBody.plainMessage(Ui.mm("<gray>" + d.breed().name() + " · max. " + NAME_MAX + " Zeichen"))))
                        .inputs(List.of(DialogInput.text("name", Ui.mm("Name")).initial(d.name().length() > NAME_MAX ? d.name().substring(0, NAME_MAX) : d.name()).maxLength(NAME_MAX).width(220).build()))
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(Ui.mm("<#7CFF7A>Speichern"), Ui.mm("<gray>Namen übernehmen"), 120,
                                DialogAction.customClick((view, audience) -> {
                                    String name = view.getText("name");
                                    plugin.getServer().getScheduler().runTask(plugin, () -> applyName(plugin, player, wolf, name));
                                }, ONCE)),
                        ActionButton.create(Ui.mm("<gray>Später"), null, 120, null))));
        player.showDialog(dialog);
    }

    private static void applyName(Pfotenfreunde plugin, Player player, Wolf wolf, String raw) {
        if (!wolf.isValid()) return;
        String name = raw == null ? "" : raw.strip().replaceAll("[^\\p{L}\\p{N} _\\-'.!]", "");
        if (name.isEmpty()) return;
        if (name.length() > NAME_MAX) name = name.substring(0, NAME_MAX);
        DogData d = new DogData(wolf);
        d.name(name);
        plugin.dogs().updateName(wolf);
        plugin.index().update(wolf);
        wolf.getWorld().spawnParticle(Particle.HEART, wolf.getLocation().add(0, wolf.getHeight() + 0.2, 0), 3, 0.3, 0.2, 0.3, 0);
        player.playSound(player.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.3f);
        player.sendMessage(Ui.msg("Dein Hund heißt jetzt <white>" + Ui.esc(name) + "</white>."));
    }

    public static void release(Pfotenfreunde plugin, Player player, Wolf wolf) {
        DogData d = new DogData(wolf);
        Dialog dialog = Dialog.create(f -> f.empty()
                .base(DialogBase.builder(Ui.mm("<#FF6B6B><b>" + Ui.esc(d.name()) + " abgeben?"))
                        .body(List.of(DialogBody.plainMessage(Ui.mm(
                                "<gray>Er kommt zurück ins Tierheim und findet dort eine neue Familie.\n<gray>Alle Trainingsfortschritte gehen <#FF6B6B>verloren</#FF6B6B>."))))
                        .canCloseWithEscape(true)
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(Ui.mm("<#FF6B6B>Ja, abgeben"), null, 120,
                                DialogAction.customClick((view, audience) -> plugin.getServer().getScheduler().runTask(plugin, () -> {
                                    if (!wolf.isValid()) return;
                                    plugin.behavior().setMode(wolf, DogData.Mode.FOLGEN);
                                    plugin.index().remove(wolf.getUniqueId());
                                    plugin.contracts().voidFor(wolf.getUniqueId());
                                    plugin.index().save();
                                    wolf.getWorld().spawnParticle(Particle.CLOUD, wolf.getLocation().add(0, 0.5, 0), 20, 0.3, 0.3, 0.3, 0.05);
                                    wolf.remove();
                                    player.sendMessage(Ui.msg(Ui.esc(d.name()) + " ist zurück im Tierheim. Mach's gut!"));
                                }), ONCE)),
                        ActionButton.create(Ui.mm("<#7CFF7A>Nein, behalten"), null, 120, null))));
        player.showDialog(dialog);
    }
}
