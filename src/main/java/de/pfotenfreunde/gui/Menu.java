package de.pfotenfreunde.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Einfaches Kisten-Menü mit Klick-Aktionen pro Slot. */
public abstract class Menu implements InventoryHolder {

    public record Click(Player player, InventoryClickEvent event) {
        public boolean shift() {
            return event.isShiftClick();
        }

        public boolean right() {
            return event.isRightClick();
        }
    }

    private final Inventory inventory;
    private final Map<Integer, Consumer<Click>> actions = new HashMap<>();

    protected Menu(int rows, String title) {
        this.inventory = Bukkit.createInventory(this, rows * 9, Ui.mm(title));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    protected abstract void build();

    public void open(Player player) {
        inventory.clear();
        actions.clear();
        build();
        player.openInventory(inventory);
    }

    /** Baut den Inhalt neu auf, ohne das Fenster zu schließen. */
    public void refresh() {
        inventory.clear();
        actions.clear();
        build();
    }

    protected void set(int slot, ItemStack item) {
        inventory.setItem(slot, item);
    }

    protected void set(int slot, ItemStack item, Consumer<Click> action) {
        inventory.setItem(slot, item);
        actions.put(slot, action);
    }

    /** Rahmen aus Glasscheiben. */
    protected void frame(Material border, Material inner) {
        int size = inventory.getSize();
        for (int i = 0; i < size; i++) {
            boolean edge = i < 9 || i >= size - 9 || i % 9 == 0 || i % 9 == 8;
            if (edge) inventory.setItem(i, Ui.filler(border));
            else if (inner != null) inventory.setItem(i, Ui.filler(inner));
        }
    }

    public static final class Listen implements Listener {
        @EventHandler
        public void onClick(InventoryClickEvent event) {
            if (!(event.getInventory().getHolder(false) instanceof Menu menu)) return;
            event.setCancelled(true);
            if (event.getClickedInventory() != event.getInventory()) return;
            Consumer<Click> action = menu.actions.get(event.getSlot());
            if (action != null && event.getWhoClicked() instanceof Player p) {
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.4f);
                action.accept(new Click(p, event));
            }
        }

        @EventHandler
        public void onDrag(InventoryDragEvent event) {
            if (event.getInventory().getHolder(false) instanceof Menu) event.setCancelled(true);
        }
    }
}
