package de.pfotenfreunde.gui;

import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.DogBrain;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Rufliste: Welche Hunde kommen, wenn man ruft (Hundepfeife, /hund rufen)?
 * Die Einstellung bleibt gespeichert, bis man sie hier wieder umstellt.
 */
public final class CallMenu extends Menu {

    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    private int page;

    public CallMenu(ServerPlayer player) {
        super(player, 5, "<#9CFF8A>📣 Rufliste <dark_gray>– wer kommt, wenn du rufst?");
    }

    @Override
    protected void build() {
        frame(Items.LIME_STAINED_GLASS_PANE, null);
        PfotenData data = PfotenData.get();
        List<PfotenData.Entry> dogs = data.of(player.getUUID());
        int pages = Math.max(1, (dogs.size() + SLOTS.length - 1) / SLOTS.length);
        page = Math.max(0, Math.min(page, pages - 1));
        int offset = page * SLOTS.length;
        long on = dogs.stream().filter(e -> e.callable).count();

        set(4, Ui.item(Items.GOAT_HORN, "<#FFD36B><b>Rufliste",
                "<gray>Klicke auf einen Hund, um festzulegen, ob er",
                "<gray>kommt, wenn du rufst (Hundepfeife, <white>/hund rufen</white>).",
                "<gray>Die Einstellung bleibt, bis du sie hier änderst.",
                "",
                "<gray>Werden gerufen: <white>" + on + "/" + dogs.size()));

        for (int i = 0; offset + i < dogs.size() && i < SLOTS.length; i++) {
            PfotenData.Entry e = dogs.get(offset + i);
            Breed b = DogData.breedOr(e.breed);
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + b.name() + " <dark_gray>·</dark_gray> <#FFD36B>Lv " + e.level);
            lore.add("");
            lore.add(e.callable ? "<#7CFF7A>● Kommt, wenn du rufst" : "<#FF6B6B>○ Bleibt, wo er ist");
            lore.add("<dark_gray>Klicken zum Umschalten");
            ItemStack icon = Ui.name(PfotenItems.icon(b.id()),
                    (e.callable ? "<#7CFF7A>✔ " : "<#FF6B6B>✖ ") + "<" + b.textColor() + "><b>" + Ui.esc(e.name), lore);
            set(SLOTS[i], e.callable ? Ui.glow(icon) : icon, c -> {
                data.setCallable(e.dog, !e.callable);
                Fx.ping(player, SoundEvents.NOTE_BLOCK_HAT, 0.6f, e.callable ? 1.6f : 0.8f);
                refresh();
            });
        }
        if (page > 0) set(37, Ui.item(Items.ARROW, "<white>◀ Vorherige Seite"), c -> {
            page--;
            refresh();
        });
        if (page < pages - 1) set(43, Ui.item(Items.ARROW, "<white>Nächste Seite ▶"), c -> {
            page++;
            refresh();
        });
        set(39, Ui.item(Items.LIME_DYE, "<#7CFF7A>Alle rufen", "<gray>Alle Hunde kommen, wenn du rufst."), c -> setAll(dogs, true));
        set(40, Ui.glow(Ui.item(Items.BELL, "<#9CFF8A><b>Jetzt rufen", "<gray>Ruft alle markierten Hunde zu dir.")), c -> {
            close();
            DogBrain.whistle(player, false);
        });
        set(41, Ui.item(Items.GRAY_DYE, "<#FF6B6B>Keinen rufen", "<gray>Alle Hunde bleiben, wo sie sind."), c -> setAll(dogs, false));
        set(36, Ui.item(Items.LEAD, "<gray>Meine Hunde"), c -> new MyDogsMenu(player).open());
        set(44, Ui.item(Items.BARRIER, "<#FF6B6B>Schließen"), c -> close());
    }

    private void setAll(List<PfotenData.Entry> dogs, boolean value) {
        for (PfotenData.Entry e : dogs) PfotenData.get().setCallable(e.dog, value);
        refresh();
    }
}
