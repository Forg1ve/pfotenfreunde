package de.pfotenfreunde.gui;

import de.pfotenfreunde.util.Ui;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/** Ja/Nein-Abfrage als kleine Truhe. */
public final class ConfirmMenu extends Menu {

    private final ItemStack info;
    private final String yes, no;
    private final Runnable onYes;
    private final Runnable onNo;

    public ConfirmMenu(ServerPlayer player, String title, ItemStack info, String yes, String no, Runnable onYes, Runnable onNo) {
        super(player, 3, title);
        this.info = info;
        this.yes = yes;
        this.no = no;
        this.onYes = onYes;
        this.onNo = onNo;
    }

    public static ItemStack info(String name, List<String> lore) {
        return Ui.item(Items.PAPER, name, lore);
    }

    @Override
    protected void build() {
        frame(Items.GRAY_STAINED_GLASS_PANE, Items.GRAY_STAINED_GLASS_PANE);
        set(13, info);
        set(11, Ui.item(Items.LIME_CONCRETE, yes), c -> {
            close();
            onYes.run();
        });
        set(15, Ui.item(Items.RED_CONCRETE, no), c -> {
            close();
            if (onNo != null) onNo.run();
        });
    }
}
