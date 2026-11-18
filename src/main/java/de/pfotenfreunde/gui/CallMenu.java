package de.pfotenfreunde.gui;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.dog.DogIndex;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Rufliste: Welche Hunde kommen, wenn man ruft (Hundepfeife, /hund rufen)?
 * Die Einstellung bleibt gespeichert, bis man sie hier wieder umstellt.
 */
public final class CallMenu extends Menu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    private final Pfotenfreunde plugin;
    private final Player player;
    private int page;

    public CallMenu(Pfotenfreunde plugin, Player player) {
        super(5, "<#9CFF8A>📣 Rufliste <dark_gray>– wer kommt, wenn du rufst?");
        this.plugin = plugin;
        this.player = player;
    }

    @Override
    protected void build() {
        frame(Material.LIME_STAINED_GLASS_PANE, null);
        List<DogIndex.Entry> dogs = plugin.index().of(player.getUniqueId());
        int pages = Math.max(1, (dogs.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(page, pages - 1));
        int offset = page * SLOTS.length;
        long on = dogs.stream().filter(e -> e.callable).count();

        set(4, Ui.item(Material.GOAT_HORN, "<#FFD36B><b>Rufliste",
                "<gray>Klicke auf einen Hund, um festzulegen, ob er",
                "<gray>kommt, wenn du rufst (Hundepfeife, <white>/hund rufen</white>).",
                "<gray>Die Einstellung bleibt, bis du sie hier änderst.",
                "",
                "<gray>Werden gerufen: <white>" + on + "/" + dogs.size()));

        for (int i = 0; offset + i < dogs.size() && i < SLOTS.length; i++) {
            DogIndex.Entry e = dogs.get(offset + i);
            Breed b = Breeds.byId(e.breed);
            if (b == null) b = Breeds.byId("mischling");
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + b.name() + " <dark_gray>·</dark_gray> <#FFD36B>Lv " + e.level);
            lore.add("");
            lore.add(e.callable ? "<#7CFF7A>● Kommt, wenn du rufst" : "<#FF6B6B>○ Bleibt, wo er ist");
            lore.add("<dark_gray>Klicken zum Umschalten");
            ItemStack icon = Ui.modelItem(Material.BONE, "breed/" + b.id(),
                    (e.callable ? "<#7CFF7A>✔ " : "<#FF6B6B>✖ ") + "<" + b.textColor() + "><b>" + Ui.esc(e.name), lore);
            set(SLOTS[i], e.callable ? Ui.glow(icon) : icon, c -> {
                plugin.index().setCallable(e.dog, !e.callable);
                plugin.index().save();
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, e.callable ? 1.6f : 0.8f);
                refresh();
            });
        }
        if (page > 0) set(37, Ui.item(Material.ARROW, "<white>◀ Vorherige Seite"), c -> {
            page--;
            refresh();
        });
        if (page < pages - 1) set(43, Ui.item(Material.ARROW, "<white>Nächste Seite ▶"), c -> {
            page++;
            refresh();
        });
        set(39, Ui.item(Material.LIME_DYE, "<#7CFF7A>Alle rufen", "<gray>Alle Hunde kommen, wenn du rufst."), c -> setAll(dogs, true));
        set(40, Ui.glow(Ui.item(Material.BELL, "<#9CFF8A><b>Jetzt rufen", "<gray>Ruft alle markierten Hunde zu dir.")), c -> {
            player.closeInventory();
            plugin.behavior().whistle(player, false);
        });
        set(41, Ui.item(Material.GRAY_DYE, "<#FF6B6B>Keinen rufen", "<gray>Alle Hunde bleiben, wo sie sind."), c -> setAll(dogs, false));
        set(36, Ui.item(Material.LEAD, "<gray>Meine Hunde"), c -> new MyDogsMenu(plugin, player).open(player));
        set(44, Ui.item(Material.BARRIER, "<#FF6B6B>Schließen"), c -> player.closeInventory());
    }

    private void setAll(List<DogIndex.Entry> dogs, boolean value) {
        for (DogIndex.Entry e : dogs) plugin.index().setCallable(e.dog, value);
        plugin.index().save();
        refresh();
    }
}
