package de.pfotenfreunde.gui;

import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Einfaches Kisten-Menü mit Klick-Aktionen pro Slot. Läuft komplett auf dem Server
 * (normale Truhen-Oberfläche), Items lassen sich nicht herausnehmen.
 */
public abstract class Menu {

    public record Click(ServerPlayer player, int button, ClickType type) {
        public boolean shift() {
            return type == ClickType.QUICK_MOVE;
        }

        public boolean right() {
            return button == 1 && type != ClickType.SWAP;
        }
    }

    protected final ServerPlayer player;
    private final int rows;
    private final String title;
    private final SimpleContainer container;
    private final Map<Integer, Consumer<Click>> actions = new HashMap<>();
    private Handle handle;

    protected Menu(ServerPlayer player, int rows, String title) {
        this.player = player;
        this.rows = rows;
        this.title = title;
        this.container = new SimpleContainer(rows * 9);
    }

    protected abstract void build();

    public void open() {
        container.clearContent();
        actions.clear();
        build();
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> {
            handle = new Handle(type(rows), id, inv, container, rows, this);
            return handle;
        }, Ui.mm(title)));
    }

    /** Baut den Inhalt neu auf, ohne das Fenster zu schließen. */
    public void refresh() {
        container.clearContent();
        actions.clear();
        build();
        if (handle != null) handle.broadcastFullState();
    }

    protected void close() {
        player.closeContainer();
    }

    protected void set(int slot, ItemStack item) {
        container.setItem(slot, item);
    }

    protected void set(int slot, ItemStack item, Consumer<Click> action) {
        container.setItem(slot, item);
        actions.put(slot, action);
    }

    /** Rahmen aus Glasscheiben. */
    protected void frame(Item border, Item inner) {
        int size = container.getContainerSize();
        for (int i = 0; i < size; i++) {
            boolean edge = i < 9 || i >= size - 9 || i % 9 == 0 || i % 9 == 8;
            if (edge) container.setItem(i, Ui.filler(border));
            else if (inner != null) container.setItem(i, Ui.filler(inner));
        }
    }

    private static MenuType<ChestMenu> type(int rows) {
        return switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }

    private void onClick(int slot, int button, ClickType type) {
        if (slot < 0 || slot >= rows * 9) return;
        Consumer<Click> action = actions.get(slot);
        if (action == null) return;
        Fx.ping(player, SoundEvents.UI_BUTTON_CLICK, 0.4f, 1.4f);
        Click click = new Click(player, button, type);
        // nach dem Klick-Paket ausführen, damit Menüwechsel sauber klappen
        Fx.later(1, () -> {
            if (player.containerMenu == handle || player.containerMenu == player.inventoryMenu) action.accept(click);
        });
    }

    /** Die eigentliche Truhen-Oberfläche: verhindert jedes Verschieben von Items. */
    private static final class Handle extends ChestMenu {
        private final Menu menu;

        Handle(MenuType<ChestMenu> type, int id, Inventory inv, Container container, int rows, Menu menu) {
            super(type, id, inv, container, rows);
            this.menu = menu;
        }

        @Override
        public void clicked(int slot, int button, ClickType type, Player player) {
            if (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE) menu.onClick(slot, button, type);
            // Inhalt und Cursor neu senden, damit der Client nichts "verschoben" anzeigt
            setCarried(ItemStack.EMPTY);
            sendAllDataToRemote();
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }
    }

    public static ItemStack pane(Item item) {
        return Ui.filler(item);
    }

    public static Item glass() {
        return Items.GRAY_STAINED_GLASS_PANE;
    }
}
