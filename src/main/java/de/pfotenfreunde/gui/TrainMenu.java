package de.pfotenfreunde.gui;

import de.pfotenfreunde.Config;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.train.Training;
import de.pfotenfreunde.util.Ui;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Übersicht aller Fähigkeiten mit Fortschritt und Start-Knopf fürs Training. */
public final class TrainMenu extends Menu {

    private static final int[] SLOTS = {11, 12, 13, 14, 15, 29, 30, 31, 32, 33};

    private final DogEntity dog;

    public TrainMenu(ServerPlayer player, DogEntity dog) {
        super(player, 6, "<#7CFF7A>🎯 Training <dark_gray>· " + Ui.esc(dog.data().name()));
        this.dog = dog;
    }

    @Override
    protected void build() {
        frame(Items.LIME_STAINED_GLASS_PANE, null);
        DogData d = dog.data();
        int cost = Config.TRAINING_ENERGIE.get();
        set(4, Ui.item(Items.BOOK, "<#FFD36B><b>So läuft das Training",
                "<gray>1. Halte <#E8A55C>Hundeleckerli</#E8A55C> im Inventar.",
                "<gray>2. Wähle unten eine Fähigkeit.",
                "<gray>3. Warte auf <#7CFF7A>JETZT!</#7CFF7A> und mache dann schnell",
                "<gray>   <white>Rechtsklick auf den Hund</white> oder drücke <white>[F]</white>.",
                "<gray>Zu früh oder zu spät zählt nicht.",
                "",
                "<gray>Leckerli dabei: <white>" + PfotenItems.countTreats(player),
                "<gray>Energie: " + Ui.bar(d.energy(), 100, 10, Ui.statColor(d.energy())) + " <dark_gray>(kostet " + cost + ")",
                "<gray>Gehorsam begrenzt alle anderen Fähigkeiten",
                "<gray>auf <white>Gehorsam-Stufe + 2</white>."));
        Skill[] skills = Skill.values();
        for (int i = 0; i < skills.length && i < SLOTS.length; i++) {
            Skill s = skills[i];
            set(SLOTS[i], skillItem(d, s), c -> {
                close();
                Training.start(player, dog, s);
            });
        }
        set(45, Ui.item(Items.ARROW, "<gray>Zurück"), c -> new DogMenu(player, dog).open());
        set(49, Ui.item(Items.BARRIER, "<#FF6B6B>Schließen"), c -> close());
    }

    private ItemStack skillItem(DogData d, Skill s) {
        int lvl = d.level(s);
        int xp = d.xp(s);
        int cap = d.cap(s);
        int talent = dog.breed().talent(s);
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Stufe " + Ui.stars(lvl, 5) + " <white>" + (lvl == 0 ? "–" : Dogs.roman(lvl)));
        if (lvl < Skill.MAX_LEVEL) {
            int from = Skill.xpForLevel(lvl), to = Skill.xpForLevel(lvl + 1);
            lore.add(Ui.bar(xp - from, to - from, 20, s.color) + " <gray>" + xp + "/" + to + " XP");
        } else {
            lore.add("<gold>Gemeistert!");
        }
        lore.add("<gray>Talent: " + Ui.stars(talent, 3) + (talent == 3 ? " <gold>Naturtalent" : talent == 2 ? " <yellow>begabt" : ""));
        lore.add("");
        for (String line : s.description) if (!line.isEmpty()) lore.add("<gray>" + line);
        lore.add("");
        if (lvl >= Skill.MAX_LEVEL) lore.add("<gold>✔ Maximal");
        else if (lvl >= cap) lore.add("<#FF6B6B>✖ Erst Gehorsam Lv" + (lvl - 1) + " trainieren");
        else lore.add("<#9CFF8A>▶ Klicken: Training starten");
        ItemStack item = Ui.item(s.icon(), "<" + s.color + "><b>" + s.displayName + "</b></" + s.color + "> <gray>Lv " + lvl, lore);
        return lvl >= Skill.MAX_LEVEL ? Ui.glow(item) : item;
    }
}
