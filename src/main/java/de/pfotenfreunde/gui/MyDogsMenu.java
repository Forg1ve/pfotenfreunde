package de.pfotenfreunde.gui;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogIndex;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;

import java.util.ArrayList;
import java.util.List;

/** Übersicht aller eigenen Hunde. */
public final class MyDogsMenu extends Menu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    private final Pfotenfreunde plugin;
    private final Player player;

    public MyDogsMenu(Pfotenfreunde plugin, Player player) {
        super(5, "<#FFB35C>🐾 Meine Hunde");
        this.plugin = plugin;
        this.player = player;
    }

    @Override
    protected void build() {
        frame(Material.ORANGE_STAINED_GLASS_PANE, null);
        List<DogIndex.Entry> dogs = plugin.index().of(player.getUniqueId());
        if (dogs.isEmpty()) {
            set(22, Ui.item(Material.BONE, "<gray>Noch kein Hund",
                    "<gray>Im <#8A5A2B>Tierheim</#8A5A2B> warten " + Breeds.all().size() + " Rassen auf dich!",
                    "", "<#9CFF8A>▶ Klicken"), c -> new AdoptMenu(plugin, player).open(player));
        }
        for (int i = 0; i < dogs.size() && i < SLOTS.length; i++) {
            DogIndex.Entry e = dogs.get(i);
            Wolf wolf = plugin.dogs().loaded(e.dog);
            if (wolf != null) plugin.index().update(wolf);
            Breed b = Breeds.byId(e.breed);
            if (b == null) b = Breeds.byId("mischling");
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + b.name() + " <dark_gray>·</dark_gray> <#FFD36B>Lv " + e.level);
            if (wolf != null) {
                DogData d = new DogData(wolf);
                lore.add("<gray>Hunger " + Ui.bar(d.hunger(), 100, 10, Ui.statColor(d.hunger())));
                lore.add("<gray>Laune  " + Ui.bar(d.mood(), 100, 10, Ui.statColor(d.mood())));
                lore.add("<gray>Modus: <white>" + DogMenu.modeText(d.mode()));
            }
            Location l = e.location();
            lore.add("<gray>Ort: <white>" + (l == null ? "unbekannt" : e.world + " " + (int) e.x + ", " + (int) e.y + ", " + (int) e.z)
                    + (wolf == null ? " <dark_gray>(nicht geladen)" : ""));
            if (l != null && l.getWorld() == player.getWorld()) lore.add("<gray>Entfernung: <white>" + (int) l.distance(player.getLocation()) + " Blöcke");
            lore.add("");
            lore.add("<#9CFF8A>Linksklick: <gray>zu dir rufen");
            lore.add("<#9CFF8A>Rechtsklick: <gray>Menü öffnen <dark_gray>(in der Nähe)");
            final Breed breed = b;
            set(SLOTS[i], Ui.modelItem(Material.BONE, "breed/" + breed.id(), "<" + breed.textColor() + "><b>" + Ui.esc(e.name), lore), c -> {
                if (c.right()) {
                    Wolf w = plugin.dogs().loaded(e.dog);
                    if (w != null && w.getWorld() == player.getWorld() && w.getLocation().distanceSquared(player.getLocation()) < 24 * 24) {
                        new DogMenu(plugin, player, w).open(player);
                    } else {
                        player.sendMessage(Ui.msg(Ui.esc(e.name) + " ist nicht in der Nähe. Linksklick ruft ihn zu dir."));
                    }
                    return;
                }
                player.closeInventory();
                plugin.dogs().call(player, e, () -> player.sendMessage(Ui.msg(Ui.esc(e.name) + " konnte nicht gefunden werden.")));
            });
        }
        int max = plugin.getConfig().getInt("adoption.max-hunde", 6);
        set(40, Ui.item(Material.OAK_DOOR, "<#8A5A2B>Tierheim", "<gray>Neuen Hund adoptieren",
                "<gray>Plätze: <white>" + dogs.size() + "/" + max), c -> new AdoptMenu(plugin, player).open(player));
        set(36, Ui.item(Material.KNOWLEDGE_BOOK, "<#FFD36B>Hilfe",
                "<white>Schleichen + Rechtsklick</white> <gray>auf deinen Hund: Menü",
                "<white>Leckerli</white> <gray>= Weizen + Knochenmehl + Fleisch",
                "<white>Tennisball</white> <gray>werfen: Apportieren trainieren",
                "<white>Fellbürste</white> <gray>& Streicheln: Laune und Bindung",
                "<white>Hundepfeife</white> <gray>ruft alle Hunde, Schleichen = Sitz",
                "<gray>Rezepte findest du im Rezeptbuch."));
        set(44, Ui.item(Material.BARRIER, "<#FF6B6B>Schließen"), c -> player.closeInventory());
    }
}
