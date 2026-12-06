package de.pfotenfreunde.gui;

import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.contract.Contracts;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.Care;
import de.pfotenfreunde.dog.DogBrain;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.dog.Elixir;
import de.pfotenfreunde.dog.Hostility;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Das Menü eines einzelnen Hundes. */
public final class DogMenu extends Menu {

    /** Maximale Namenslänge (lang genug für "Holländischer Schäferhund"). */
    public static final int NAME_MAX = 32;

    private final DogEntity dog;

    public DogMenu(ServerPlayer player, DogEntity dog) {
        super(player, 6, title(dog));
        this.dog = dog;
    }

    private static String title(DogEntity dog) {
        Breed b = dog.breed();
        return "<" + b.textColor() + ">🐾 " + Ui.esc(dog.data().name()) + " <dark_gray>· " + b.name();
    }

    private boolean alive() {
        if (dog.isAlive() && !dog.isRemoved() && Dogs.isOwner(dog, player)) return true;
        close();
        Ui.send(player, "Der Hund ist nicht mehr da.");
        return false;
    }

    @Override
    protected void build() {
        DogData d = dog.data();
        Breed b = dog.breed();
        frame(Items.GRAY_STAINED_GLASS_PANE, null);

        // ---------- Kopf: Steckbrief
        List<String> info = new ArrayList<>();
        info.add("<" + b.tier().color + ">" + b.tier().displayName + " <dark_gray>·</dark_gray> <gray>" + Dogs.sizeText(b)
                + (dog.isBaby() ? " <dark_gray>·</dark_gray> <#FF9DE2>Welpe" : ""));
        info.add("<gray><i>" + b.lore() + "</i>");
        info.add("");
        info.add("<gray>Gesamtstufe: <#FFD36B>Lv " + d.totalLevel() + "</#FFD36B><dark_gray>/50");
        info.add("<gray>Leben: <#FF6B6B>" + (int) Math.ceil(dog.getHealth()) + "/" + (int) dog.getMaxHealth() + " ❤");
        info.add("<gray>Trainings: <white>" + d.trainings());
        info.add("<gray>" + d.ageText());
        info.add("<gray>Modus: <white>" + fullModeText(d));
        info.add("<gray>Effekte: <white>" + (d.effects().isEmpty() ? "keine" : String.join(", ", d.effects().stream().map(e -> e.displayName).toList())));
        set(4, Ui.glow(Ui.name(PfotenItems.icon(b.id()), "<" + b.textColor() + "><b>" + Ui.esc(d.name()), info)));

        // ---------- Werte
        set(10, stat(Items.COOKED_BEEF, "Hunger", d.hunger(), "Satt durch Leckerli oder Fleisch.", "Hungrige Hunde lernen langsamer."));
        set(11, stat(Items.POPPY, "Laune", d.mood(), "Streicheln, Bürsten, Spielen, Kunststücke.", "Gute Laune = längeres Trainingsfenster."));
        set(12, stat(Items.SUGAR, "Energie", d.energy(), "Training kostet Energie.", "Sitzende Hunde erholen sich schneller."));
        set(13, Ui.name(PfotenItems.icon("herz"), "<#FF6B6B>Bindung",
                List.of(Ui.bar(d.bond(), 100, 20, "#FF6B6B") + " <white>" + d.bond(), "",
                        "<gray>Wächst mit Pflege und Training.", "<gray>Mehr Bindung = mehr Trainings-XP.")));
        set(14, Ui.item(Items.IRON_CHESTPLATE, "<#A9B4C2>Rüstung",
                Ui.bar(d.armor(), Math.max(1, d.maxArmor()), 20, "#A9B4C2") + " <white>" + (int) d.armor() + "/" + d.maxArmor(),
                "",
                "<gray>Fängt Schaden ab und nutzt sich bei",
                "<gray>jedem Angriff ab. Erholt sich außerhalb",
                "<gray>des Kampfes von selbst.",
                "<gray>Mehr Rüstung durch <#FFB36B>Robustheit</#FFB36B> (+3 pro Stufe)."));
        int slots = d.effectSlots();
        List<String> effLore = new ArrayList<>();
        effLore.add("<gray>Plätze: " + Ui.stars(slots, 4) + " <white>" + d.effects().size() + "/" + slots + " belegt");
        for (Elixir e : d.effects()) effLore.add(" <" + e.color + ">● " + e.displayName);
        effLore.add("");
        effLore.add("<gray>Mehr Plätze durch <#6FE3D2>Elixiere</#6FE3D2>-Training");
        effLore.add("<gray>und eine höhere Gesamtstufe.");
        effLore.add("");
        effLore.add("<#9CFF8A>▶ Klicken");
        set(16, Ui.glow(Ui.item(Items.BREWING_STAND, "<#6FE3D2><b>Trank-Effekte", effLore)),
                c -> new EffectMenu(player, dog).open());

        // ---------- Pflege
        set(19, Ui.name(PfotenItems.icon("herz"), "<#FF9DE2>Streicheln", List.of("<gray>Laune +4, Bindung +1")), c -> {
            if (!alive()) return;
            Care.pet(player, dog);
            refresh();
        });
        set(20, Ui.item(PfotenItems.LECKERLI.get(), "<#E8A55C>Leckerli geben",
                "<gray>Hunger +12, Laune +3", "<dark_gray>Verbraucht 1 Hundeleckerli"), c -> {
            if (!alive()) return;
            Care.feedTreat(player, dog);
            refresh();
        });
        set(21, Ui.item(PfotenItems.BUERSTE.get(), "<#C68650>Bürsten",
                "<gray>Nimm die <white>Fellbürste</white> in die Hand", "<gray>und mache Rechtsklick auf den Hund."));

        int sniff = d.level(Skill.SPUERNASE);
        set(23, skillButton(Items.SPYGLASS, Skill.SPUERNASE, "<#C59BFF>Schnüffeln",
                sniff == 0 ? "<gray>Lässt Monster in der Nähe aufleuchten." : "<gray>Monster aufleuchten lassen"
                        + (sniff >= 3 ? " & Erze finden" : "") + ".",
                "<dark_gray>Abklingzeit 25 s · 3 Energie"), c -> {
            if (!alive()) return;
            close();
            DogBrain.sniff(dog, player);
        });
        set(24, skillButton(Items.CAKE, Skill.KUNSTSTUECKE, "<#FF9DE2>Kunststücke", "<gray>Lass ihn zeigen, was er kann!", ""),
                c -> new TrickMenu(player, dog).open());
        set(25, Ui.glow(Ui.item(Items.TARGET, "<#7CFF7A><b>Training",
                "<gray>Trainiere eine der " + Skill.values().length + " Fähigkeiten",
                "<gray>im Reaktions-Minispiel.",
                "",
                "<#9CFF8A>▶ Klicken")), c -> new TrainMenu(player, dog).open());

        // ---------- Modi
        DogData.Mode mode = d.mode();
        set(28, mode(Items.LEAD, "<#9CFF8A>Folgen", "Folgt dir überallhin.", mode == DogData.Mode.FOLGEN), c -> {
            if (!alive()) return;
            DogBrain.setMode(dog, DogData.Mode.FOLGEN);
            refresh();
        });
        set(29, mode(Items.RED_BED, "<#7FD1FF>Sitz", "Wartet hier und ruht sich aus.", mode == DogData.Mode.SITZ), c -> {
            if (!alive()) return;
            if (dog.isVehicle()) {
                Ui.send(player, "Erst absteigen.");
                return;
            }
            DogBrain.setMode(dog, DogData.Mode.SITZ);
            refresh();
        });
        boolean canGuard = d.level(Skill.GEHORSAM) >= 1;
        set(30, mode(canGuard ? Items.SHIELD : Items.BARRIER, "<#FF8A8A>Ort bewachen",
                canGuard ? "Bleibt hier und bewacht den Ort (Radius " + (6 + 2 * d.level(Skill.BEWACHEN)) + ")." : "Benötigt Gehorsam Lv1.",
                mode == DogData.Mode.WACHE), c -> {
            if (!alive()) return;
            if (!canGuard) {
                Ui.send(player, "Bewachen lernt " + Ui.esc(d.name()) + " ab <#7FD1FF>Gehorsam Lv1</#7FD1FF>.");
                return;
            }
            if (dog.isVehicle()) {
                Ui.send(player, "Erst absteigen.");
                return;
            }
            DogBrain.setMode(dog, DogData.Mode.WACHE);
            Ui.send(player, Ui.esc(d.name()) + " bewacht jetzt diesen Ort. <dark_gray>(Pfeife oder Menü holt ihn zurück)");
            refresh();
        });
        boolean canHeel = d.level(Skill.BEI_FUSS) >= 1;
        boolean heel = d.heel();
        set(31, toggle(canHeel ? Items.LEATHER_BOOTS : Items.BARRIER, "<#9CFF8A>Bei Fuß", heel, List.of(
                "<gray>Bleibt ganz dicht an deiner Seite",
                "<gray>und läuft nicht mehr herum.",
                "<gray>Schaltet automatisch auf <white>Folgen</white>.",
                "<dark_gray>Ball holen und Begleitschutz gehen trotzdem.",
                canHeel ? "" : "<#FF6B6B>Benötigt Bei Fuß Lv1 (Training).")), c -> {
            if (!alive()) return;
            if (!canHeel) {
                Ui.send(player, "Trainiere zuerst <#9CFF8A>Bei Fuß</#9CFF8A> auf Stufe 1.");
                return;
            }
            DogData dd = dog.data();
            dd.heel(!heel);
            if (!heel && dd.mode() != DogData.Mode.FOLGEN) DogBrain.setMode(dog, DogData.Mode.FOLGEN);
            if (heel) dog.getNavigation().stop();
            refresh();
        });
        boolean canEscort = d.level(Skill.BEWACHEN) >= 1;
        boolean escort = d.escort();
        set(32, toggle(canEscort ? Items.IRON_SWORD : Items.BARRIER, "<#FF8A8A>Begleitschutz", escort, List.of(
                "<gray>Kombinierbar mit <white>Folgen</white>: Er folgt dir und",
                "<gray>greift feindliche Monster in deiner Nähe an",
                "<gray>(Radius " + (6 + 2 * d.level(Skill.BEWACHEN)) + "). Villager und Tiere lässt er in Ruhe.",
                canEscort ? "" : "<#FF6B6B>Benötigt Bewachen Lv1.")), c -> {
            if (!alive()) return;
            if (!canEscort) {
                Ui.send(player, "Begleitschutz gibt es ab <#FF8A8A>Bewachen Lv1</#FF8A8A>.");
                return;
            }
            dog.data().escort(!escort);
            if (escort) dog.setTarget(null);
            refresh();
        });
        int auraLevel = d.level(Skill.AURA);
        boolean aura = d.aura();
        set(33, toggle(auraLevel >= 1 ? Items.SCULK_SHRIEKER : Items.BARRIER, "<#B08CFF>Aura", aura, List.of(
                "<gray>Kombinierbar mit jedem Modus: Monster wagen",
                "<gray>sich nicht näher als <white>" + DogBrain.AURA_RADIUS + " Blöcke</white> heran.",
                "<gray>Vertreibt: <white>" + Hostility.tierText(Math.max(1, auraLevel)),
                "<dark_gray>Kostet etwas Energie, solange sie aktiv ist.",
                auraLevel >= 1 ? "" : "<#FF6B6B>Benötigt Aura Lv1 (Training).")), c -> {
            if (!alive()) return;
            if (auraLevel < 1) {
                Ui.send(player, "Trainiere zuerst <#B08CFF>Aura</#B08CFF> auf Stufe 1.");
                return;
            }
            DogData dd = dog.data();
            if (!aura && dd.energy() < 5) {
                Ui.send(player, Ui.esc(dd.name()) + " ist zu müde für die Aura.");
                return;
            }
            dd.aura(!aura);
            Fx.sound(dog, aura ? SoundEvents.SCULK_SHRIEKER_BREAK : SoundEvents.SCULK_SHRIEKER_SHRIEK, 0.6f, 1.4f);
            refresh();
        });
        boolean fetch = d.fetchEnabled();
        set(34, Ui.item(fetch ? Items.SLIME_BALL : Items.GRAY_DYE, "<#FFD36B>Beute einsammeln: " + (fetch ? "<#7CFF7A>An" : "<#FF6B6B>Aus"),
                "<gray>Ab <#FFD36B>Apportieren Lv1</#FFD36B> bringt er dir",
                "<gray>herumliegende Items (z. B. Mob-Drops).",
                "",
                "<#9CFF8A>▶ Klicken zum Umschalten"), c -> {
            if (!alive()) return;
            dog.data().fetchEnabled(!fetch);
            refresh();
        });
        set(37, Ui.item(Items.NAME_TAG, "<white>Umbenennen", "<gray>Gib deinem Hund einen neuen Namen."), c -> {
            if (!alive()) return;
            rename(player, dog);
        });
        DyeColor collar = dog.getCollarColor();
        set(38, Ui.item(DyeItem.byColor(collar), "<white>Halsband-Farbe", "<gray>Aktuell: <white>" + collar.getName().replace('_', ' '),
                "<#9CFF8A>▶ Klicken für die nächste Farbe"), c -> {
            if (!alive()) return;
            dog.setCollarColor(DyeColor.byId((dog.getCollarColor().getId() + 1) % 16));
            refresh();
        });

        // ---------- Reitmodus
        boolean ride = d.ride();
        set(40, toggle(Items.SADDLE, "<#FFB35C>Reitmodus", ride, List.of(
                "<gray>" + Ui.esc(d.name()) + " wächst auf Reitgröße und du kannst",
                "<gray>aufsitzen: <white>Rechtsklick</white> auf ihn.",
                "<gray>WASD lenken, Leertaste springen,",
                "<gray>im Wasser schwimmt er dich ans Ufer.",
                "<gray>Sprinten = schneller, Schleichen = absteigen.",
                dog.isBaby() ? "<#FF6B6B>Nur für ausgewachsene Hunde." : "")), c -> {
            if (!alive()) return;
            close();
            DogBrain.toggleRide(player, dog);
        });

        // ---------- Fußleiste
        set(45, Ui.item(Items.ARROW, "<gray>Meine Hunde"), c -> new MyDogsMenu(player).open());
        set(49, Ui.item(Items.BARRIER, "<#FF6B6B>Schließen"), c -> close());
        Contracts.Contract active = Contracts.activeFor(dog.getUUID());
        List<String> contractLore = new ArrayList<>();
        contractLore.add("<gray>Stelle einen <white>Hundevertrag</white> aus, um");
        contractLore.add("<gray>" + Ui.esc(d.name()) + " einem anderen Spieler zu übergeben –");
        contractLore.add("<gray>auf Wunsch gegen einen Preis.");
        contractLore.add("");
        if (active != null) {
            contractLore.add("<#FFD36B>Offener Vertrag: " + (active.buyer == null ? "für jeden" : "für " + Ui.esc(active.buyerName))
                    + (active.price > 0 ? ", " + active.price + "× " + Dogs.currencyName() : ", kostenlos"));
            contractLore.add("<dark_gray>Ein neuer Vertrag ersetzt den alten.");
            contractLore.add("");
        }
        contractLore.add("<#9CFF8A>▶ Klicken");
        set(52, Ui.item(PfotenItems.VERTRAG.get(), "<#E8C170>📜 Besitz übertragen", contractLore), c -> {
            if (!alive()) return;
            Contracts.startCreate(player, dog);
        });
        set(53, Ui.item(Items.OAK_DOOR, "<#FF6B6B>Ins Tierheim abgeben", "<dark_gray>Mit Bestätigung"), c -> {
            if (!alive()) return;
            release(player, dog);
        });
    }

    private ItemStack stat(Item m, String name, int value, String l1, String l2) {
        String color = Ui.statColor(value);
        return Ui.item(m, "<" + color + ">" + name, Ui.bar(value, 100, 20, color) + " <white>" + value, "", "<gray>" + l1, "<gray>" + l2);
    }

    private ItemStack skillButton(Item m, Skill s, String name, String l1, String l2) {
        DogData d = dog.data();
        List<String> lore = new ArrayList<>();
        lore.add("<gray>" + s.displayName + " Lv " + d.level(s) + " " + Ui.stars(d.level(s), 5));
        lore.add(l1);
        if (!l2.isEmpty()) lore.add(l2);
        lore.add("");
        lore.add("<#9CFF8A>▶ Klicken");
        return Ui.item(m, name, lore);
    }

    private static ItemStack mode(Item m, String name, String desc, boolean active) {
        ItemStack it = Ui.item(m, name + (active ? " <#7CFF7A>✔" : ""), "<gray>" + desc, "", active ? "<#7CFF7A>Aktiv" : "<#9CFF8A>▶ Klicken");
        return active ? Ui.glow(it) : it;
    }

    private static ItemStack toggle(Item m, String name, boolean on, List<String> lore) {
        List<String> l = new ArrayList<>();
        for (String s : lore) if (!s.isEmpty()) l.add(s);
        l.add("");
        l.add(on ? "<#7CFF7A>● An <dark_gray>– Klicken zum Ausschalten" : "<#FF6B6B>○ Aus <dark_gray>– Klicken zum Einschalten");
        ItemStack it = Ui.item(m, name + (on ? " <#7CFF7A>✔" : ""), l);
        return on ? Ui.glow(it) : it;
    }

    public static String fullModeText(DogData d) {
        StringBuilder sb = new StringBuilder(modeText(d.mode()));
        if (d.heel() && d.mode() == DogData.Mode.FOLGEN) sb.append(" + Bei Fuß");
        if (d.escort() && d.mode() == DogData.Mode.FOLGEN) sb.append(" + Begleitschutz");
        if (d.aura()) sb.append(" + Aura");
        if (d.ride()) sb.append(" + Reitmodus");
        return sb.toString();
    }

    public static String modeText(DogData.Mode mode) {
        return switch (mode) {
            case FOLGEN -> "Folgen";
            case SITZ -> "Sitz";
            case WACHE -> "Ort bewachen";
        };
    }

    // ------------------------------------------------------------------ Umbenennen & Abgeben

    public static void rename(ServerPlayer player, DogEntity dog) {
        DogData d = dog.data();
        Prompt.ask(player, "<gradient:#FFB35C:#FF7AA8><b>Wie soll dein Hund heißen?</b></gradient> <gray>(" + dog.breed().name()
                + ", jetzt: <white>" + Ui.esc(d.name()) + "</white>, max. " + NAME_MAX + " Zeichen)", raw -> applyName(player, dog, raw));
    }

    private static void applyName(ServerPlayer player, DogEntity dog, String raw) {
        if (!dog.isAlive()) return;
        String name = raw == null ? "" : raw.strip().replaceAll("[^\\p{L}\\p{N} _\\-'.!]", "");
        if (name.isEmpty()) {
            Ui.send(player, "Dieser Name geht leider nicht.");
            return;
        }
        if (name.length() > NAME_MAX) name = name.substring(0, NAME_MAX);
        dog.data().name(name);
        dog.updateName();
        PfotenData.get().update(dog);
        Fx.particle(dog, ParticleTypes.HEART, dog.getBbHeight() + 0.2, 3, 0.3, 0);
        Fx.ping(player, SoundEvents.WOLF_AMBIENT, 1f, 1.3f);
        Ui.send(player, "Dein Hund heißt jetzt <white>" + Ui.esc(name) + "</white>.");
    }

    public static void release(ServerPlayer player, DogEntity dog) {
        DogData d = dog.data();
        new ConfirmMenu(player, "<#FF6B6B><b>" + Ui.esc(d.name()) + " abgeben?",
                ConfirmMenu.info("<#FF6B6B>" + Ui.esc(d.name()) + " abgeben?", List.of(
                        "<gray>Er kommt zurück ins Tierheim und findet",
                        "<gray>dort eine neue Familie.",
                        "<gray>Alle Trainingsfortschritte gehen <#FF6B6B>verloren</#FF6B6B>.")),
                "<#FF6B6B>Ja, abgeben", "<#7CFF7A>Nein, behalten", () -> {
            if (!dog.isAlive() || !Dogs.isOwner(dog, player)) return;
            dog.ejectPassengers();
            PfotenData.get().remove(dog.getUUID());
            Contracts.voidFor(dog.getUUID());
            Care.forget(dog.getUUID());
            DogBrain.forget(dog);
            Fx.particle(dog, ParticleTypes.CLOUD, 0.5, 20, 0.3, 0.05);
            ItemStack carried = dog.getMainHandItem();
            if (!carried.isEmpty()) dog.spawnAtLocation(carried.copy());
            dog.discard();
            Ui.send(player, Ui.esc(d.name()) + " ist zurück im Tierheim. Mach's gut!");
        }, null).open();
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
