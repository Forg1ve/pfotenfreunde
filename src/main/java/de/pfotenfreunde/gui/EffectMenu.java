package de.pfotenfreunde.gui;

import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogBrain;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Elixir;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Trank-Effekte wählen: bis zu 4 gleichzeitig, je nach freigeschalteten Plätzen. */
public final class EffectMenu extends Menu {

    private static final int[] SLOT_VIEW = {11, 12, 14, 15};
    private static final int[] EFFECT_SLOTS = {28, 29, 30, 31, 32, 33, 34, 40};
    private static final int[][] REQUIREMENTS = {{0, 0}, {2, 8}, {4, 18}, {5, 30}}; // {Elixiere-Stufe, Gesamtstufe}

    private final DogEntity dog;

    public EffectMenu(ServerPlayer player, DogEntity dog) {
        super(player, 6, "<#6FE3D2>⚗ Trank-Effekte <dark_gray>· " + Ui.esc(dog.data().name()));
        this.dog = dog;
    }

    @Override
    protected void build() {
        frame(Items.CYAN_STAINED_GLASS_PANE, null);
        DogData d = dog.data();
        List<Elixir> active = d.effects();
        int slots = d.effectSlots();

        set(4, Ui.item(Items.BOOK, "<#FFD36B><b>So funktioniert's",
                "<gray>Wähle unten Effekte aus, die dein Hund",
                "<gray>dauerhaft trägt. Er startet mit <white>1 Platz</white>.",
                "<gray>Weitere Plätze brauchen beides:",
                "<gray><#6FE3D2>Elixiere</#6FE3D2>-Training <white>und</white> Gesamtstufe.",
                "",
                "<gray>Elixiere: <white>Lv " + d.level(Skill.ELIXIERE) + "</white>  Gesamtstufe: <white>Lv " + d.totalLevel()));

        for (int i = 0; i < 4; i++) {
            boolean unlocked = i < slots;
            Elixir in = i < active.size() ? active.get(i) : null;
            int[] req = REQUIREMENTS[i];
            if (in != null) {
                final Elixir e = in;
                set(SLOT_VIEW[i], Ui.glow(Ui.item(e.icon(), "<" + e.color + "><b>Platz " + (i + 1) + ": " + e.displayName,
                        "<gray>" + e.description, "", "<#FF8A8A>▶ Klicken zum Entfernen")), c -> toggle(e));
            } else if (unlocked) {
                set(SLOT_VIEW[i], Ui.item(Items.GLASS_BOTTLE, "<#7CFF7A>Platz " + (i + 1) + ": frei", "<gray>Wähle unten einen Effekt aus."));
            } else {
                set(SLOT_VIEW[i], Ui.item(Items.IRON_BARS, "<dark_gray>Platz " + (i + 1) + ": gesperrt",
                        check(d.level(Skill.ELIXIERE) >= req[0]) + " <gray>Elixiere Lv" + req[0],
                        check(d.totalLevel() >= req[1]) + " <gray>Gesamtstufe Lv" + req[1]));
            }
        }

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
            ItemStack item = Ui.item(e.icon(), "<" + e.color + ">" + e.displayName + (on ? " <#7CFF7A>✔" : ""), lore);
            set(EFFECT_SLOTS[i], on ? Ui.glow(item) : item, c -> toggle(e));
        }
        set(45, Ui.item(Items.ARROW, "<gray>Zurück"), c -> new DogMenu(player, dog).open());
        set(49, Ui.item(Items.BARRIER, "<#FF6B6B>Schließen"), c -> close());
    }

    private static String check(boolean ok) {
        return ok ? "<#7CFF7A>✔" : "<#FF6B6B>✖";
    }

    private void toggle(Elixir e) {
        if (!dog.isAlive()) {
            close();
            return;
        }
        DogData d = dog.data();
        List<Elixir> active = new ArrayList<>(d.effects());
        if (active.remove(e)) {
            dog.removeEffect(e.type());
            Fx.ping(player, SoundEvents.BREWING_STAND_BREW, 0.5f, 0.8f);
        } else {
            if (active.size() >= d.effectSlots()) {
                Ui.send(player, "Alle Effekt-Plätze sind belegt. Mehr Plätze gibt es mit <#6FE3D2>Elixiere</#6FE3D2>-Training und höherer Stufe.");
                return;
            }
            active.add(e);
            Fx.ping(player, SoundEvents.BREWING_STAND_BREW, 0.7f, 1.4f);
            Fx.particle(dog, ParticleTypes.WITCH, dog.getBbHeight(), 12, 0.3, 0.02);
        }
        d.effects(active);
        DogBrain.applyEffects(dog, d);
        refresh();
    }
}
