package de.pfotenfreunde.gui;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogManager;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;

import java.util.ArrayList;
import java.util.List;

/** Das Menü eines einzelnen Hundes. */
public final class DogMenu extends Menu {

    private final Pfotenfreunde plugin;
    private final Player player;
    private final Wolf wolf;

    public DogMenu(Pfotenfreunde plugin, Player player, Wolf wolf) {
        super(6, title(wolf));
        this.plugin = plugin;
        this.player = player;
        this.wolf = wolf;
    }

    private static String title(Wolf wolf) {
        DogData d = new DogData(wolf);
        return "<" + d.breed().textColor() + ">🐾 " + Ui.esc(d.name()) + " <dark_gray>· " + d.breed().name();
    }

    private boolean alive() {
        if (wolf.isValid() && !wolf.isDead()) return true;
        player.closeInventory();
        player.sendMessage(Ui.msg("Der Hund ist nicht mehr da."));
        return false;
    }

    @Override
    protected void build() {
        DogData d = new DogData(wolf);
        Breed b = d.breed();
        frame(Material.GRAY_STAINED_GLASS_PANE, null);

        // ---------- Kopf: Steckbrief
        List<String> info = new ArrayList<>();
        info.add("<" + b.tier().color + ">" + b.tier().displayName + " <dark_gray>·</dark_gray> <gray>" + DogManager.sizeText(b)
                + (wolf.isAdult() ? "" : " <dark_gray>·</dark_gray> <#FF9DE2>Welpe"));
        info.add("<gray><i>" + b.lore() + "</i>");
        info.add("");
        info.add("<gray>Gesamtstufe: <#FFD36B>Lv " + d.totalLevel() + "</#FFD36B><dark_gray>/40");
        info.add("<gray>Leben: <#FF6B6B>" + (int) Math.ceil(wolf.getHealth()) + "/" + (int) DogManager.maxHealth(wolf) + " ❤");
        info.add("<gray>Trainings: <white>" + d.trainings());
        info.add("<gray>" + d.ageText());
        info.add("<gray>Modus: <white>" + fullModeText(d));
        info.add("<gray>Effekte: <white>" + (d.effects().isEmpty() ? "keine" : String.join(", ", d.effects().stream().map(e -> e.displayName).toList())));
        set(4, Ui.glow(Ui.modelItem(Material.BONE, "breed/" + b.id(), "<" + b.textColor() + "><b>" + Ui.esc(d.name()), info)));

        // ---------- Werte
        set(10, stat(Material.COOKED_BEEF, "Hunger", d.hunger(), "Satt durch Leckerli oder Fleisch.", "Hungrige Hunde lernen langsamer."));
        set(11, stat(Material.POPPY, "Laune", d.mood(), "Streicheln, Bürsten, Spielen, Kunststücke.", "Gute Laune = längeres Trainingsfenster."));
        set(12, stat(Material.SUGAR, "Energie", d.energy(), "Training kostet Energie.", "Sitzende Hunde erholen sich schneller."));
        set(13, Ui.modelItem(Material.RED_DYE, "herz", "<#FF6B6B>Bindung",
                List.of(Ui.bar(d.bond(), 100, 20, "#FF6B6B") + " <white>" + d.bond(), "",
                        "<gray>Wächst mit Pflege und Training.", "<gray>Mehr Bindung = mehr Trainings-XP.")));
        set(14, Ui.item(Material.IRON_CHESTPLATE, "<#A9B4C2>Rüstung",
                Ui.bar(d.armor(), Math.max(1, d.maxArmor()), 20, "#A9B4C2") + " <white>" + (int) d.armor() + "/" + d.maxArmor(),
                "",
                "<gray>Fängt Schaden ab und nutzt sich bei",
                "<gray>jedem Angriff ab. Erholt sich außerhalb",
                "<gray>des Kampfes von selbst.",
                "<gray>Mehr Rüstung durch <#FFB36B>Robustheit</#FFB36B> (+3 pro Stufe)."));
        int slots = d.effectSlots();
        List<String> effLore = new ArrayList<>();
        effLore.add("<gray>Plätze: " + Ui.stars(slots, 4) + " <white>" + d.effects().size() + "/" + slots + " belegt");
        for (de.pfotenfreunde.dog.Elixir e : d.effects()) effLore.add(" <" + e.color + ">● " + e.displayName);
        effLore.add("");
        effLore.add("<gray>Mehr Plätze durch <#6FE3D2>Elixiere</#6FE3D2>-Training");
        effLore.add("<gray>und eine höhere Gesamtstufe.");
        effLore.add("");
        effLore.add("<#9CFF8A>▶ Klicken");
        set(16, Ui.glow(Ui.item(Material.BREWING_STAND, "<#6FE3D2><b>Trank-Effekte", effLore)),
                c -> new EffectMenu(plugin, player, wolf).open(player));

        // ---------- Pflege
        set(19, Ui.modelItem(Material.RED_DYE, "herz", "<#FF9DE2>Streicheln", List.of("<gray>Laune +4, Bindung +1")), c -> {
            if (!alive()) return;
            plugin.care().pet(player, wolf);
            refresh();
        });
        set(20, Ui.modelItem(Material.COOKIE, "leckerli", "<#E8A55C>Leckerli geben",
                List.of("<gray>Hunger +12, Laune +3", "<dark_gray>Verbraucht 1 Hundeleckerli")), c -> {
            if (!alive()) return;
            plugin.care().feedTreat(player, wolf);
            refresh();
        });
        set(21, Ui.modelItem(Material.BRUSH, "buerste", "<#C68650>Bürsten",
                List.of("<gray>Nimm die <white>Fellbürste</white> in die Hand", "<gray>und mache Rechtsklick auf den Hund.")));

        set(23, skillButton(Material.SPYGLASS, Skill.SPUERNASE, "<#C59BFF>Schnüffeln",
                d.level(Skill.SPUERNASE) == 0 ? "<gray>Lässt Monster in der Nähe aufleuchten." : "<gray>Monster aufleuchten lassen"
                        + (d.level(Skill.SPUERNASE) >= 3 ? " & Erze finden" : "") + ".",
                "<dark_gray>Abklingzeit 25 s · 3 Energie"), c -> {
            if (!alive()) return;
            player.closeInventory();
            plugin.behavior().sniff(wolf, player);
        });
        set(24, skillButton(Material.CAKE, Skill.KUNSTSTUECKE, "<#FF9DE2>Kunststücke", "<gray>Lass ihn zeigen, was er kann!", ""),
                c -> new TrickMenu(plugin, player, wolf).open(player));
        set(25, Ui.glow(Ui.item(Material.TARGET, "<#7CFF7A><b>Training",
                "<gray>Trainiere eine der " + Skill.values().length + " Fähigkeiten",
                "<gray>im Reaktions-Minispiel.",
                "",
                "<#9CFF8A>▶ Klicken")), c -> new TrainMenu(plugin, player, wolf).open(player));

        // ---------- Modi
        DogData.Mode mode = d.mode();
        set(28, mode(Material.LEAD, "<#9CFF8A>Folgen", "Folgt dir überallhin.", mode == DogData.Mode.FOLGEN), c -> {
            if (!alive()) return;
            plugin.behavior().setMode(wolf, DogData.Mode.FOLGEN);
            refresh();
        });
        set(29, mode(Material.RED_BED, "<#7FD1FF>Sitz", "Wartet hier und ruht sich aus.", mode == DogData.Mode.SITZ), c -> {
            if (!alive()) return;
            plugin.behavior().setMode(wolf, DogData.Mode.SITZ);
            refresh();
        });
        boolean canGuard = d.level(Skill.GEHORSAM) >= 1;
        set(30, mode(canGuard ? Material.SHIELD : Material.BARRIER, "<#FF8A8A>Ort bewachen",
                canGuard ? "Bleibt hier und bewacht den Ort (Radius " + (6 + 2 * d.level(Skill.BEWACHEN)) + ")." : "Benötigt Gehorsam Lv1.",
                mode == DogData.Mode.WACHE), c -> {
            if (!alive()) return;
            if (!canGuard) {
                player.sendMessage(Ui.msg("Bewachen lernt " + Ui.esc(d.name()) + " ab <#7FD1FF>Gehorsam Lv1</#7FD1FF>."));
                return;
            }
            plugin.behavior().setMode(wolf, DogData.Mode.WACHE);
            player.sendMessage(Ui.msg(Ui.esc(d.name()) + " bewacht jetzt diesen Ort. <dark_gray>(Pfeife oder Menü holt ihn zurück)"));
            refresh();
        });
        // ---------- Zusätze, die sich mit dem Grundmodus kombinieren lassen
        boolean canHeel = d.level(Skill.BEI_FUSS) >= 1;
        boolean heel = d.heel();
        set(31, toggle(canHeel ? Material.LEATHER_BOOTS : Material.BARRIER, "<#9CFF8A>Bei Fuß", heel, List.of(
                "<gray>Bleibt ganz dicht an deiner Seite",
                "<gray>und läuft nicht mehr herum.",
                "<gray>Schaltet automatisch auf <white>Folgen</white>.",
                "<dark_gray>Ball holen und Begleitschutz gehen trotzdem.",
                canHeel ? "" : "<#FF6B6B>Benötigt Bei Fuß Lv1 (Training).")), c -> {
            if (!alive()) return;
            if (!canHeel) {
                player.sendMessage(Ui.msg("Trainiere zuerst <#9CFF8A>Bei Fuß</#9CFF8A> auf Stufe 1."));
                return;
            }
            new DogData(wolf).heel(!heel);
            if (!heel && new DogData(wolf).mode() != DogData.Mode.FOLGEN) plugin.behavior().setMode(wolf, DogData.Mode.FOLGEN);
            if (heel) wolf.getPathfinder().stopPathfinding();
            refresh();
        });
        boolean canEscort = d.level(Skill.BEWACHEN) >= 1;
        boolean escort = d.escort();
        set(32, toggle(canEscort ? Material.IRON_SWORD : Material.BARRIER, "<#FF8A8A>Begleitschutz", escort, List.of(
                "<gray>Kombinierbar mit <white>Folgen</white>: Er folgt dir und",
                "<gray>greift feindliche Monster in deiner Nähe an",
                "<gray>(Radius " + (6 + 2 * d.level(Skill.BEWACHEN)) + "). Villager und Tiere lässt er in Ruhe.",
                canEscort ? "" : "<#FF6B6B>Benötigt Bewachen Lv1.")), c -> {
            if (!alive()) return;
            if (!canEscort) {
                player.sendMessage(Ui.msg("Begleitschutz gibt es ab <#FF8A8A>Bewachen Lv1</#FF8A8A>."));
                return;
            }
            new DogData(wolf).escort(!escort);
            if (escort) wolf.setTarget(null);
            refresh();
        });
        int auraLevel = d.level(Skill.AURA);
        boolean aura = d.aura();
        set(33, toggle(auraLevel >= 1 ? Material.SCULK_SHRIEKER : Material.BARRIER, "<#B08CFF>Aura", aura, List.of(
                "<gray>Kombinierbar mit jedem Modus: Monster wagen",
                "<gray>sich nicht näher als <white>" + de.pfotenfreunde.dog.DogBehavior.AURA_RADIUS + " Blöcke</white> heran.",
                "<gray>Vertreibt: <white>" + de.pfotenfreunde.dog.Hostility.tierText(Math.max(1, auraLevel)),
                "<dark_gray>Kostet etwas Energie, solange sie aktiv ist.",
                auraLevel >= 1 ? "" : "<#FF6B6B>Benötigt Aura Lv1 (Training).")), c -> {
            if (!alive()) return;
            if (auraLevel < 1) {
                player.sendMessage(Ui.msg("Trainiere zuerst <#B08CFF>Aura</#B08CFF> auf Stufe 1."));
                return;
            }
            DogData dd = new DogData(wolf);
            if (!aura && dd.energy() < 5) {
                player.sendMessage(Ui.msg(Ui.esc(dd.name()) + " ist zu müde für die Aura."));
                return;
            }
            dd.aura(!aura);
            wolf.getWorld().playSound(wolf.getLocation(), aura ? org.bukkit.Sound.BLOCK_SCULK_SHRIEKER_BREAK : org.bukkit.Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 0.6f, 1.4f);
            refresh();
        });
        boolean fetch = d.fetchEnabled();
        set(34, Ui.item(fetch ? Material.SLIME_BALL : Material.GRAY_DYE, "<#FFD36B>Beute einsammeln: " + (fetch ? "<#7CFF7A>An" : "<#FF6B6B>Aus"),
                "<gray>Ab <#FFD36B>Apportieren Lv1</#FFD36B> bringt er dir",
                "<gray>herumliegende Items (z. B. Mob-Drops).",
                "",
                "<#9CFF8A>▶ Klicken zum Umschalten"), c -> {
            if (!alive()) return;
            new DogData(wolf).fetchEnabled(!fetch);
            refresh();
        });
        set(37, Ui.item(Material.NAME_TAG, "<white>Umbenennen", "<gray>Gib deinem Hund einen neuen Namen."), c -> {
            if (!alive()) return;
            player.closeInventory();
            Dialogs.rename(plugin, player, wolf);
        });
        DyeColor collar = wolf.getCollarColor();
        set(38, Ui.item(dye(collar), "<white>Halsband-Farbe", "<gray>Aktuell: <white>" + collar.name().toLowerCase().replace('_', ' '),
                "<#9CFF8A>▶ Klicken für die nächste Farbe"), c -> {
            if (!alive()) return;
            DyeColor[] all = DyeColor.values();
            wolf.setCollarColor(all[(wolf.getCollarColor().ordinal() + 1) % all.length]);
            refresh();
        });

        // ---------- Reitmodus
        boolean ride = d.ride();
        set(40, toggle(Material.SADDLE, "<#FFB35C>Reitmodus", ride, List.of(
                "<gray>" + Ui.esc(d.name()) + " wächst auf Reitgröße und du kannst",
                "<gray>aufsitzen: <white>Rechtsklick</white> auf ihn.",
                "<gray>WASD lenken, Leertaste springen,",
                "<gray>Sprinten = schneller, Schleichen = absteigen.",
                wolf.isAdult() ? "" : "<#FF6B6B>Nur für ausgewachsene Hunde.")), c -> {
            if (!alive()) return;
            player.closeInventory();
            plugin.rides().toggle(player, wolf);
        });

        // ---------- Fußleiste
        set(45, Ui.item(Material.ARROW, "<gray>Meine Hunde"), c -> new MyDogsMenu(plugin, player).open(player));
        set(49, Ui.item(Material.BARRIER, "<#FF6B6B>Schließen"), c -> player.closeInventory());
        de.pfotenfreunde.contract.ContractManager.Contract active = plugin.contracts().activeFor(wolf.getUniqueId());
        List<String> contractLore = new ArrayList<>();
        contractLore.add("<gray>Stelle einen <white>Hundevertrag</white> aus, um");
        contractLore.add("<gray>" + Ui.esc(d.name()) + " einem anderen Spieler zu übergeben –");
        contractLore.add("<gray>auf Wunsch gegen einen Preis.");
        contractLore.add("");
        if (active != null) {
            contractLore.add("<#FFD36B>Offener Vertrag: " + (active.buyer == null ? "für jeden" : "für " + Ui.esc(active.buyerName))
                    + (active.price > 0 ? ", " + active.price + "× " + plugin.dogs().currencyName() : ", kostenlos"));
            contractLore.add("<dark_gray>Ein neuer Vertrag ersetzt den alten.");
            contractLore.add("");
        }
        contractLore.add("<#9CFF8A>▶ Klicken");
        set(52, Ui.modelItem(Material.PAPER, "vertrag", "<#E8C170>📜 Besitz übertragen", contractLore), c -> {
            if (!alive()) return;
            player.closeInventory();
            plugin.contracts().openCreateDialog(player, wolf);
        });
        set(53, Ui.item(Material.OAK_DOOR, "<#FF6B6B>Ins Tierheim abgeben", "<dark_gray>Mit Bestätigung"), c -> {
            if (!alive()) return;
            player.closeInventory();
            Dialogs.release(plugin, player, wolf);
        });
    }

    private org.bukkit.inventory.ItemStack stat(Material m, String name, int value, String l1, String l2) {
        String color = Ui.statColor(value);
        return Ui.item(m, "<" + color + ">" + name, Ui.bar(value, 100, 20, color) + " <white>" + value, "", "<gray>" + l1, "<gray>" + l2);
    }

    private org.bukkit.inventory.ItemStack skillButton(Material m, Skill s, String name, String l1, String l2) {
        DogData d = new DogData(wolf);
        List<String> lore = new ArrayList<>();
        lore.add("<gray>" + s.displayName + " Lv " + d.level(s) + " " + Ui.stars(d.level(s), 5));
        lore.add(l1);
        if (!l2.isEmpty()) lore.add(l2);
        lore.add("");
        lore.add("<#9CFF8A>▶ Klicken");
        return Ui.item(m, name, lore);
    }

    private static org.bukkit.inventory.ItemStack mode(Material m, String name, String desc, boolean active) {
        org.bukkit.inventory.ItemStack it = Ui.item(m, name + (active ? " <#7CFF7A>✔" : ""),
                "<gray>" + desc, "", active ? "<#7CFF7A>Aktiv" : "<#9CFF8A>▶ Klicken");
        return active ? Ui.glow(it) : it;
    }

    private static org.bukkit.inventory.ItemStack toggle(Material m, String name, boolean on, List<String> lore) {
        List<String> l = new ArrayList<>();
        for (String s : lore) if (!s.isEmpty()) l.add(s);
        l.add("");
        l.add(on ? "<#7CFF7A>● An <dark_gray>– Klicken zum Ausschalten" : "<#FF6B6B>○ Aus <dark_gray>– Klicken zum Einschalten");
        org.bukkit.inventory.ItemStack it = Ui.item(m, name + (on ? " <#7CFF7A>✔" : ""), l);
        return on ? Ui.glow(it) : it;
    }

    public static String fullModeText(DogData d) {
        StringBuilder sb = new StringBuilder(modeText(d.mode()));
        if (d.heel() && d.mode() == DogData.Mode.FOLGEN) sb.append(" + Bei Fuß");
        if (d.escort() && d.mode() == DogData.Mode.FOLGEN) sb.append(" + Begleitschutz");
        if (d.aura()) sb.append(" + Aura");
        return sb.toString();
    }

    public static String modeText(DogData.Mode mode) {
        return switch (mode) {
            case FOLGEN -> "Folgen";
            case SITZ -> "Sitz";
            case WACHE -> "Ort bewachen";
        };
    }

    private static Material dye(DyeColor c) {
        Material m = Material.matchMaterial(c.name() + "_DYE");
        return m == null ? Material.WHITE_DYE : m;
    }
}
