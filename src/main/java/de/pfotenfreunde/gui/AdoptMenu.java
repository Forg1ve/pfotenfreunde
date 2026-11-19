package de.pfotenfreunde.gui;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogManager;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Das Tierheim: hier adoptiert man Hunde aller Rassen. */
public final class AdoptMenu extends Menu {

    private final Pfotenfreunde plugin;
    private final Player player;
    private static final int PER_PAGE = 28;
    private int page;

    public AdoptMenu(Pfotenfreunde plugin, Player player) {
        super(6, "<#8A5A2B>🏠 Tierheim <dark_gray>– wähle deinen Hund");
        this.plugin = plugin;
        this.player = player;
    }

    @Override
    protected void build() {
        frame(Material.BROWN_STAINED_GLASS_PANE, null);
        List<Breed> breeds = Breeds.all();
        int pages = Math.max(1, (breeds.size() + PER_PAGE - 1) / PER_PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        int i = page * PER_PAGE;
        if (page > 0) set(48, Ui.item(Material.ARROW, "<white>◀ Vorherige Seite", "<gray>Seite " + page + "/" + pages), c -> {
            page--;
            refresh();
        });
        if (page < pages - 1) set(50, Ui.item(Material.ARROW, "<white>Nächste Seite ▶",
                "<gray>Seite " + (page + 2) + "/" + pages,
                "<gray>Noch <white>" + (breeds.size() - (page + 1) * PER_PAGE) + "</white> weitere Rassen"), c -> {
            page++;
            refresh();
        });
        for (int row = 1; row <= 4; row++) {
            for (int col = 1; col <= 7; col++) {
                if (i >= breeds.size() || i >= (page + 1) * PER_PAGE) break;
                Breed b = breeds.get(i++);
                set(row * 9 + col, icon(b), c -> adopt(b));
            }
        }
        int owned = plugin.index().count(player.getUniqueId());
        int max = plugin.dogs().maxDogs();
        set(49, Ui.item(Material.BOOK, "<#FFD36B>So funktioniert's",
                "<gray>Klicke auf eine Rasse, um sie zu adoptieren.",
                "<gray>Jede Rasse hat eigene <white>Talente</white>, Größe",
                "<gray>und Geschwindigkeit.",
                "",
                "<gray>Rassen: <white>" + breeds.size() + (pages > 1 ? "</white> <dark_gray>· Seite " + (page + 1) + "/" + pages : ""),
                "<gray>Deine Hunde: <white>" + owned + (max > 0 ? "/" + max : ""),
                "<gray>Bezahlt wird mit: <white>" + currencyName()));
        set(45, Ui.item(Material.LEAD, "<#9CFF8A>Meine Hunde", "<gray>Zur Übersicht deiner Hunde"),
                c -> new MyDogsMenu(plugin, player).open(player));
        set(53, Ui.item(Material.BARRIER, "<#FF6B6B>Schließen"), c -> player.closeInventory());
    }

    private ItemStack icon(Breed b) {
        List<String> lore = new ArrayList<>();
        lore.add("<" + b.tier().color + ">" + b.tier().displayName);
        lore.add("<gray><i>" + b.lore() + "</i>");
        lore.add("");
        lore.add("<gray>Größe: <white>" + DogManager.sizeText(b));
        lore.add("<gray>Tempo: " + Ui.stars((int) Math.round(Math.max(1, Math.min(5, (b.speed() - 0.85) / 0.1 + 1))), 5));
        lore.add("<gray>Leben: <#FF6B6B>" + (int) b.health() + " ❤</#FF6B6B>  <gray>Biss: <white>" + (int) b.damage());
        lore.add("");
        lore.add("<gray>Talente:");
        boolean any = false;
        for (Skill s : Skill.values()) {
            int t = b.talent(s);
            if (t <= 1) continue;
            any = true;
            lore.add(" <" + s.color + ">" + s.displayName + "</" + s.color + "> " + Ui.stars(t, 3)
                    + (t == 3 ? " <gold>Naturtalent" : " <yellow>begabt"));
        }
        if (!any) lore.add(" <dark_gray>Allrounder");
        lore.add("");
        lore.add(priceLine(b));
        lore.add("<#9CFF8A>▶ Klicken zum Adoptieren");
        return Ui.modelItem(Material.BONE, "breed/" + b.id(), "<" + b.textColor() + "><b>" + b.name(), lore);
    }

    private boolean firstFree() {
        return plugin.getConfig().getBoolean("adoption.erster-hund-gratis", true) && plugin.index().count(player.getUniqueId()) == 0;
    }

    private String priceLine(Breed b) {
        if (firstFree()) return "<gray>Preis: <#7CFF7A>Gratis</#7CFF7A> <dark_gray>(dein erster Hund)";
        int cost = plugin.dogs().adoptionCost(b);
        return cost == 0 ? "<gray>Preis: <#7CFF7A>Gratis" : "<gray>Preis: <white>" + cost + "× " + currencyName();
    }

    private Material currency() {
        return plugin.dogs().currency();
    }

    private String currencyName() {
        return plugin.dogs().currencyName();
    }

    private void adopt(Breed b) {
        int max = plugin.dogs().maxDogs();
        if (!plugin.dogs().canTakeAnotherDog(player)) {
            player.sendMessage(Ui.msg("Du hast schon <white>" + max + "</white> Hunde – mehr passen nicht in dein Zuhause."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        boolean free = firstFree() || player.hasPermission("pfotenfreunde.gratis");
        int cost = free ? 0 : plugin.dogs().adoptionCost(b);
        if (cost > 0) {
            if (!plugin.dogs().takeCurrency(player, cost)) {
                player.sendMessage(Ui.msg("Dafür brauchst du <white>" + cost + "× " + currencyName() + "</white>. "
                        + "<dark_gray>(du hast " + plugin.dogs().countCurrency(player) + ")"));
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }
            player.sendMessage(Ui.msg("<white>" + cost + "× " + currencyName() + "</white> bezahlt."));
        }
        player.closeInventory();
        Wolf wolf = player.getWorld().spawn(player.getLocation(), Wolf.class, w -> {
            if (plugin.getConfig().getBoolean("adoption.als-welpe", true)) w.setAge(-24000);
        });
        plugin.dogs().makeDog(wolf, b, player, b.name());
        wolf.getWorld().spawnParticle(Particle.HEART, wolf.getLocation().add(0, 0.6, 0), 8, 0.4, 0.3, 0.4, 0);
        wolf.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, wolf.getLocation().add(0, 0.5, 0), 30, 0.3, 0.3, 0.3, 0.2);
        player.playSound(player.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.5f);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.5f, 1.4f);
        player.sendMessage(Ui.msg("Willkommen zu Hause, kleiner <" + b.textColor() + ">" + b.name() + "</" + b.textColor() + ">! "
                + "<white>Schleichen + Rechtsklick</white> öffnet sein Menü."));
        Dialogs.rename(plugin, player, wolf);
    }
}
