package de.pfotenfreunde.gui;

import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.Care;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Tricks;
import de.pfotenfreunde.util.Ui;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Auswahl der freigeschalteten Kunststücke. */
public final class TrickMenu extends Menu {

    private final DogEntity dog;

    public TrickMenu(ServerPlayer player, DogEntity dog) {
        super(player, 3, "<#FF9DE2>✨ Kunststücke <dark_gray>· " + Ui.esc(dog.data().name()));
        this.dog = dog;
    }

    @Override
    protected void build() {
        Item[] icons = {Items.RABBIT_FOOT, Items.COMPASS, Items.FEATHER, Items.JUKEBOX, Items.FIREWORK_ROCKET};
        frame(Items.PINK_STAINED_GLASS_PANE, null);
        int level = dog.data().level(Skill.KUNSTSTUECKE);
        Tricks.Trick[] tricks = Tricks.Trick.values();
        for (int i = 0; i < tricks.length; i++) {
            Tricks.Trick t = tricks[i];
            if (level >= t.level) {
                set(11 + i, Ui.item(icons[i], "<#FF9DE2><b>" + t.displayName, "<gray>" + t.description, "",
                        "<gray>Laune +3 · kostet 2 Energie", "<#9CFF8A>▶ Klicken zum Vorführen"),
                        c -> Care.trick(player, dog, t));
            } else {
                set(11 + i, Ui.item(Items.GRAY_DYE, "<dark_gray>??? <gray>" + t.displayName,
                        "<gray>Freigeschaltet ab", "<#FF9DE2>Kunststücke Lv" + t.level));
            }
        }
        set(18, Ui.item(Items.ARROW, "<gray>Zurück"), c -> new DogMenu(player, dog).open());
    }
}
