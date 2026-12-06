package de.pfotenfreunde.gui;

import de.pfotenfreunde.Config;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.util.Ui;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Übersicht aller eigenen Hunde. */
public final class MyDogsMenu extends Menu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    private int page;

    public MyDogsMenu(ServerPlayer player) {
        super(player, 5, "<#FFB35C>🐾 Meine Hunde");
    }

    @Override
    protected void build() {
        frame(Items.ORANGE_STAINED_GLASS_PANE, null);
        PfotenData data = PfotenData.get();
        List<PfotenData.Entry> dogs = data.of(player.getUUID());
        if (dogs.isEmpty()) {
            set(22, Ui.item(Items.BONE, "<gray>Noch kein Hund",
                    "<gray>Im <#C08A5B>Tierheim</#C08A5B> warten " + Breeds.all().size() + " Rassen auf dich!",
                    "", "<#9CFF8A>▶ Klicken"), c -> new AdoptMenu(player).open());
        }
        int pages = Math.max(1, (dogs.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(page, pages - 1));
        int offset = page * SLOTS.length;
        if (page > 0) set(37, Ui.item(Items.ARROW, "<white>◀ Vorherige Seite", "<gray>Seite " + page + "/" + pages), c -> {
            page--;
            refresh();
        });
        if (page < pages - 1) set(43, Ui.item(Items.ARROW, "<white>Nächste Seite ▶", "<gray>Seite " + (page + 2) + "/" + pages), c -> {
            page++;
            refresh();
        });
        for (int i = 0; offset + i < dogs.size() && i < SLOTS.length; i++) {
            PfotenData.Entry e = dogs.get(offset + i);
            DogEntity dog = Dogs.loaded(e.dog);
            if (dog != null) data.update(dog);
            Breed b = DogData.breedOr(e.breed);
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + b.name() + " <dark_gray>·</dark_gray> <#FFD36B>Lv " + e.level);
            if (dog != null) {
                DogData d = dog.data();
                lore.add("<gray>Hunger " + Ui.bar(d.hunger(), 100, 10, Ui.statColor(d.hunger())));
                lore.add("<gray>Laune  " + Ui.bar(d.mood(), 100, 10, Ui.statColor(d.mood())));
                lore.add("<gray>Modus: <white>" + DogMenu.fullModeText(d));
            }
            String dim = e.dim == null ? "unbekannt" : e.dim.replace("minecraft:", "");
            lore.add("<gray>Ort: <white>" + (e.dim == null ? "unbekannt" : dim + " " + (int) e.x + ", " + (int) e.y + ", " + (int) e.z)
                    + (dog == null ? " <dark_gray>(nicht geladen)" : ""));
            if (e.dim != null && e.dim.equals(player.level().dimension().location().toString())) {
                lore.add("<gray>Entfernung: <white>" + (int) e.pos().distanceTo(player.position()) + " Blöcke");
            }
            lore.add("");
            lore.add("<#9CFF8A>Linksklick: <gray>zu dir rufen");
            lore.add("<#9CFF8A>Rechtsklick: <gray>Menü öffnen <dark_gray>(in der Nähe)");
            set(SLOTS[i], Ui.name(PfotenItems.icon(b.id()), "<" + b.textColor() + "><b>" + Ui.esc(e.name), lore), c -> {
                if (c.right()) {
                    DogEntity w = Dogs.loaded(e.dog);
                    if (w != null && w.level() == player.level() && w.distanceToSqr(player) < 24 * 24) {
                        new DogMenu(player, w).open();
                    } else {
                        Ui.send(player, Ui.esc(e.name) + " ist nicht in der Nähe. Linksklick ruft ihn zu dir.");
                    }
                    return;
                }
                close();
                Dogs.call(player, e, () -> Ui.send(player, Ui.esc(e.name) + " konnte nicht gefunden werden."));
            });
        }
        int max = Config.MAX_HUNDE.get();
        set(40, Ui.item(Items.OAK_DOOR, "<#C08A5B>Tierheim", "<gray>Neuen Hund adoptieren",
                "<gray>Deine Hunde: <white>" + dogs.size() + (max > 0 ? "/" + max : "")), c -> new AdoptMenu(player).open());
        set(36, Ui.item(Items.KNOWLEDGE_BOOK, "<#FFD36B>Hilfe",
                "<white>Schleichen + Rechtsklick</white> <gray>auf deinen Hund: Menü",
                "<white>Leckerli</white> <gray>= Weizen + Knochenmehl + Fleisch",
                "<white>Tennisball</white> <gray>werfen: Apportieren trainieren",
                "<white>Fellbürste</white> <gray>& Streicheln: Laune und Bindung",
                "<white>Hundepfeife</white> <gray>ruft alle Hunde, Schleichen = Sitz",
                "<white>Reitmodus</white> <gray>im Hund-Menü: reiten & schwimmen",
                "<gray>Rezepte findest du im Rezeptbuch bzw. JEI."));
        set(38, Ui.item(Items.GOAT_HORN, "<#9CFF8A>Rufliste", "<gray>Lege fest, welche Hunde kommen,",
                "<gray>wenn du sie rufst.", "<dark_gray>Auch: Schleichen + Linksklick in die Luft"), c -> new CallMenu(player).open());
        set(44, Ui.item(Items.BARRIER, "<#FF6B6B>Schließen"), c -> close());
    }
}
