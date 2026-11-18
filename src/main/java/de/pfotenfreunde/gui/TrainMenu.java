package de.pfotenfreunde.gui;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogManager;
import de.pfotenfreunde.train.TrainingManager;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Übersicht aller Fähigkeiten mit Fortschritt und Start-Knopf fürs Training. */
public final class TrainMenu extends Menu {

    private static final int[] SLOTS = {11, 12, 13, 14, 15, 29, 30, 31, 32, 33};

    private final Pfotenfreunde plugin;
    private final Player player;
    private final Wolf wolf;

    public TrainMenu(Pfotenfreunde plugin, Player player, Wolf wolf) {
        super(6, "<#7CFF7A>🎯 Training <dark_gray>· " + Ui.esc(new DogData(wolf).name()));
        this.plugin = plugin;
        this.player = player;
        this.wolf = wolf;
    }

    @Override
    protected void build() {
        frame(Material.LIME_STAINED_GLASS_PANE, null);
        DogData d = new DogData(wolf);
        int cost = plugin.getConfig().getInt("training.energie-kosten", 12);
        set(4, Ui.item(Material.BOOK, "<#FFD36B><b>So läuft das Training",
                "<gray>1. Halte <#E8A55C>Hundeleckerli</#E8A55C> im Inventar.",
                "<gray>2. Wähle unten eine Fähigkeit.",
                "<gray>3. Warte auf <#7CFF7A>JETZT!</#7CFF7A> und mache dann schnell",
                "<gray>   <white>Rechtsklick auf den Hund</white> oder drücke <white>[F]</white>.",
                "<gray>Zu früh oder zu spät zählt nicht.",
                "",
                "<gray>Leckerli dabei: <white>" + TrainingManager.countTreats(player),
                "<gray>Energie: " + Ui.bar(d.energy(), 100, 10, Ui.statColor(d.energy())) + " <dark_gray>(kostet " + cost + ")",
                "<gray>Gehorsam begrenzt alle anderen Fähigkeiten",
                "<gray>auf <white>Gehorsam-Stufe + 2</white>."));
        Skill[] skills = Skill.values();
        for (int i = 0; i < skills.length && i < SLOTS.length; i++) {
            Skill s = skills[i];
            set(SLOTS[i], skillItem(d, s), c -> {
                player.closeInventory();
                plugin.training().start(player, wolf, s);
            });
        }
        set(45, Ui.item(Material.ARROW, "<gray>Zurück"), c -> new DogMenu(plugin, player, wolf).open(player));
        set(49, Ui.item(Material.BARRIER, "<#FF6B6B>Schließen"), c -> player.closeInventory());
    }

    private ItemStack skillItem(DogData d, Skill s) {
        int lvl = d.level(s);
        int xp = d.xp(s);
        int cap = d.cap(s);
        int talent = d.breed().talent(s);
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Stufe " + Ui.stars(lvl, 5) + " <white>" + DogManager.roman(Math.max(lvl, 0)).replace("0", "–"));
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
        ItemStack item = Ui.item(s.icon, "<" + s.color + "><b>" + s.displayName + "</b></" + s.color + "> <gray>Lv " + lvl, lore);
        return lvl >= Skill.MAX_LEVEL ? Ui.glow(item) : item;
    }
}
