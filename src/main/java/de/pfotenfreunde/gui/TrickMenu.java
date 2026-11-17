package de.pfotenfreunde.gui;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.Tricks;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;

/** Auswahl der freigeschalteten Kunststücke. */
public final class TrickMenu extends Menu {

    private static final Material[] ICONS = {Material.RABBIT_FOOT, Material.COMPASS, Material.FEATHER, Material.JUKEBOX, Material.FIREWORK_ROCKET};

    private final Pfotenfreunde plugin;
    private final Player player;
    private final Wolf wolf;

    public TrickMenu(Pfotenfreunde plugin, Player player, Wolf wolf) {
        super(3, "<#FF9DE2>✨ Kunststücke <dark_gray>· " + Ui.esc(new DogData(wolf).name()));
        this.plugin = plugin;
        this.player = player;
        this.wolf = wolf;
    }

    @Override
    protected void build() {
        frame(Material.PINK_STAINED_GLASS_PANE, null);
        int level = new DogData(wolf).level(Skill.KUNSTSTUECKE);
        Tricks.Trick[] tricks = Tricks.Trick.values();
        for (int i = 0; i < tricks.length; i++) {
            Tricks.Trick t = tricks[i];
            boolean unlocked = level >= t.level;
            if (unlocked) {
                set(11 + i, Ui.item(ICONS[i], "<#FF9DE2><b>" + t.displayName, "<gray>" + t.description, "",
                        "<gray>Laune +3 · kostet 2 Energie", "<#9CFF8A>▶ Klicken zum Vorführen"),
                        c -> plugin.care().trick(player, wolf, t));
            } else {
                set(11 + i, Ui.item(Material.GRAY_DYE, "<dark_gray>??? <gray>" + t.displayName,
                        "<gray>Freigeschaltet ab", "<#FF9DE2>Kunststücke Lv" + t.level));
            }
        }
        set(18, Ui.item(Material.ARROW, "<gray>Zurück"), c -> new DogMenu(plugin, player, wolf).open(player));
    }
}
