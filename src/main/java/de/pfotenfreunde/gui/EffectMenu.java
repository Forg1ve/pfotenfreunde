package de.pfotenfreunde.gui;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.Elixir;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;

import java.util.ArrayList;
import java.util.List;

/** Trank-Effekte wählen: bis zu 4 gleichzeitig, je nach freigeschalteten Plätzen. */
public final class EffectMenu extends Menu {

    private static final int[] SLOT_VIEW = {11, 12, 14, 15};
    private static final int[] EFFECT_SLOTS = {28, 29, 30, 31, 32, 33, 34, 40};
    private static final int[][] REQUIREMENTS = {{0, 0}, {2, 8}, {4, 18}, {5, 30}}; // {Elixiere-Stufe, Gesamtstufe}

    private final Pfotenfreunde plugin;
    private final Player player;
    private final Wolf wolf;

    public EffectMenu(Pfotenfreunde plugin, Player player, Wolf wolf) {
        super(6, "<#6FE3D2>⚗ Trank-Effekte <dark_gray>· " + Ui.esc(new DogData(wolf).name()));
        this.plugin = plugin;
        this.player = player;
        this.wolf = wolf;
    }

    @Override
    protected void build() {
        frame(Material.CYAN_STAINED_GLASS_PANE, null);
        DogData d = new DogData(wolf);
        List<Elixir> active = d.effects();
        int slots = d.effectSlots();

        set(4, Ui.item(Material.BOOK, "<#FFD36B><b>So funktioniert's",
                "<gray>Wähle unten Effekte aus, die dein Hund",
                "<gray>dauerhaft trägt. Er startet mit <white>1 Platz</white>.",
                "<gray>Weitere Plätze brauchen beides:",
                "<gray><#6FE3D2>Elixiere</#6FE3D2>-Training <white>und</white> Gesamtstufe.",
                "",
                "<gray>Elixiere: <white>Lv " + d.level(Skill.ELIXIERE) + "</white>  Gesamtstufe: <white>Lv " + d.totalLevel()));

        // Platz-Anzeige
        for (int i = 0; i < 4; i++) {
            boolean unlocked = i < slots;
            Elixir in = i < active.size() ? active.get(i) : null;
            int[] req = REQUIREMENTS[i];
            if (in != null) {
                final Elixir e = in;
                set(SLOT_VIEW[i], Ui.glow(Ui.item(e.icon, "<" + e.color + "><b>Platz " + (i + 1) + ": " + e.displayName,
                        "<gray>" + e.description, "", "<#FF8A8A>▶ Klicken zum Entfernen")), c -> toggle(e));
            } else if (unlocked) {
                set(SLOT_VIEW[i], Ui.item(Material.GLASS_BOTTLE, "<#7CFF7A>Platz " + (i + 1) + ": frei",
                        "<gray>Wähle unten einen Effekt aus."));
            } else {
                set(SLOT_VIEW[i], Ui.item(Material.IRON_BARS, "<dark_gray>Platz " + (i + 1) + ": gesperrt",
                        check(d.level(Skill.ELIXIERE) >= req[0]) + " <gray>Elixiere Lv" + req[0],
                        check(d.totalLevel() >= req[1]) + " <gray>Gesamtstufe Lv" + req[1]));
            }
        }

        // Auswahl
        Elixir[] all = Elixir.values();
        for (int i = 0; i < all.length && i < EFFECT_SLOTS.length; i++) {
            Elixir e = all[i];
            boolean on = active.contains(e);
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + e.description);
            lore.add("");
            if (on) lore.add("<#7CFF7A>● Aktiv <dark_gray>– Klicken zum Entfernen");
            else if (active.size() >= slots) lore.add("<#FF6B6B>Alle Plätze belegt <dark_gray>– erst einen entfernen");
            else lore.add("<#9CFF8A>▶ Klicken zum Aktivieren");
            var item = Ui.item(e.icon, "<" + e.color + ">" + e.displayName + (on ? " <#7CFF7A>✔" : ""), lore);
            set(EFFECT_SLOTS[i], on ? Ui.glow(item) : item, c -> toggle(e));
        }
        set(45, Ui.item(Material.ARROW, "<gray>Zurück"), c -> new DogMenu(plugin, player, wolf).open(player));
        set(49, Ui.item(Material.BARRIER, "<#FF6B6B>Schließen"), c -> player.closeInventory());
    }

    private static String check(boolean ok) {
        return ok ? "<#7CFF7A>✔" : "<#FF6B6B>✖";
    }

    private void toggle(Elixir e) {
        if (!wolf.isValid()) {
            player.closeInventory();
            return;
        }
        DogData d = new DogData(wolf);
        List<Elixir> active = new ArrayList<>(d.effects());
        if (active.remove(e)) {
            wolf.removePotionEffect(e.type);
            player.playSound(player.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.5f, 0.8f);
        } else {
            if (active.size() >= d.effectSlots()) {
                player.sendMessage(Ui.msg("Alle Effekt-Plätze sind belegt. Mehr Plätze gibt es mit <#6FE3D2>Elixiere</#6FE3D2>-Training und höherer Stufe."));
                return;
            }
            active.add(e);
            player.playSound(player.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.7f, 1.4f);
            wolf.getWorld().spawnParticle(Particle.WITCH, wolf.getLocation().add(0, wolf.getHeight(), 0), 12, 0.3, 0.3, 0.3, 0.02);
        }
        d.effects(active);
        plugin.behavior().applyEffects(wolf, d);
        refresh();
    }
}
