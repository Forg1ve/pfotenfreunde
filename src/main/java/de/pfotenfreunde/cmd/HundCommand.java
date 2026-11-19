package de.pfotenfreunde.cmd;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogIndex;
import de.pfotenfreunde.gui.AdoptMenu;
import de.pfotenfreunde.gui.DogMenu;
import de.pfotenfreunde.gui.MyDogsMenu;
import de.pfotenfreunde.gui.Ui;
import de.pfotenfreunde.item.CustomItems;
import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** /hund – Hauptbefehl des Plugins. */
public final class HundCommand implements BasicCommand {

    private final Pfotenfreunde plugin;

    public HundCommand(Pfotenfreunde plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(CommandSourceStack source, String[] args) {
        CommandSender sender = source.getSender();
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("admin")) {
            admin(sender, args);
            return;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Ui.msg("Nur für Spieler. Admin-Befehle: /hund admin ..."));
            return;
        }
        switch (sub) {
            case "" -> {
                if (plugin.index().count(player.getUniqueId()) == 0) new AdoptMenu(plugin, player).open(player);
                else new MyDogsMenu(plugin, player).open(player);
            }
            case "tierheim", "adoptieren" -> new AdoptMenu(plugin, player).open(player);
            case "liste", "meine" -> new MyDogsMenu(plugin, player).open(player);
            case "menu", "menü" -> {
                Wolf near = nearestOwn(player);
                if (near == null) player.sendMessage(Ui.msg("Kein eigener Hund in der Nähe."));
                else new DogMenu(plugin, player, near).open(player);
            }
            case "rufen" -> {
                List<DogIndex.Entry> dogs = plugin.index().of(player.getUniqueId());
                String name = args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : null;
                int n = 0;
                for (DogIndex.Entry e : dogs) {
                    if (name != null && !e.name.equalsIgnoreCase(name)) continue;
                    if (name == null && !e.callable) continue; // ohne Namen nur die zum Rufen eingestellten
                    plugin.dogs().call(player, e, () -> player.sendMessage(Ui.msg(Ui.esc(e.name) + " wurde nicht gefunden.")));
                    n++;
                }
                player.sendMessage(Ui.msg(n == 0 ? "Kein passender Hund gefunden." : n + " Hund(e) gerufen."));
            }
            case "pack" -> {
                plugin.sendPack(player);
                player.sendMessage(Ui.msg("Ressourcenpaket wird gesendet …"));
            }
            case "stop" -> plugin.training().stop(player);
            case "reiten" -> {
                Wolf near = nearestOwn(player);
                if (near == null) player.sendMessage(Ui.msg("Kein eigener Hund in der Nähe."));
                else plugin.rides().toggle(player, near);
            }
            case "rufliste", "ruf" -> new de.pfotenfreunde.gui.CallMenu(plugin, player).open(player);
            default -> help(sender);
        }
    }

    private Wolf nearestOwn(Player player) {
        Wolf best = null;
        double bestDist = 16 * 16;
        for (Wolf w : plugin.dogs().loadedDogs(player.getUniqueId())) {
            if (w.getWorld() != player.getWorld()) continue;
            double d = w.getLocation().distanceSquared(player.getLocation());
            if (d < bestDist) {
                best = w;
                bestDist = d;
            }
        }
        return best;
    }

    private void help(CommandSender sender) {
        sender.sendMessage(Ui.mm(Ui.PREFIX + "<white>Befehle"));
        sender.sendMessage(Ui.mm(" <#FFD36B>/hund</#FFD36B> <gray>– Meine Hunde bzw. Tierheim"));
        sender.sendMessage(Ui.mm(" <#FFD36B>/hund tierheim</#FFD36B> <gray>– Hund adoptieren"));
        sender.sendMessage(Ui.mm(" <#FFD36B>/hund menu</#FFD36B> <gray>– Menü des nächsten Hundes"));
        sender.sendMessage(Ui.mm(" <#FFD36B>/hund rufen [Name]</#FFD36B> <gray>– Hunde zu dir rufen"));
        sender.sendMessage(Ui.mm(" <#FFD36B>/hund rufliste</#FFD36B> <gray>– festlegen, welche Hunde gerufen werden"));
        sender.sendMessage(Ui.mm(" <#FFD36B>/hund pack</#FFD36B> <gray>– Ressourcenpaket neu laden"));
        sender.sendMessage(Ui.mm(" <#FFD36B>/hund stop</#FFD36B> <gray>– Training abbrechen"));
        sender.sendMessage(Ui.mm(" <#FFB35C>/hund reiten</#FFB35C> <gray>– Reitmodus des nächsten Hundes an/aus"));
        if (sender.hasPermission("pfotenfreunde.admin")) {
            sender.sendMessage(Ui.mm(" <#FF8A8A>/hund admin items [Spieler]</#FF8A8A> <gray>– Starter-Set"));
            sender.sendMessage(Ui.mm(" <#FF8A8A>/hund admin geben <Rasse> [Spieler]</#FF8A8A> <gray>– Hund schenken"));
            sender.sendMessage(Ui.mm(" <#FF8A8A>/hund admin max</#FF8A8A> <gray>– nächsten eigenen Hund maximieren"));
            sender.sendMessage(Ui.mm(" <#FF8A8A>/hund admin rassen</#FF8A8A> <gray>– alle Rassen nebeneinander spawnen"));
        }
    }

    private void admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("pfotenfreunde.admin")) {
            sender.sendMessage(Ui.msg("Dafür fehlt dir die Berechtigung."));
            return;
        }
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (action) {
            case "items" -> {
                Player target = args.length > 2 ? Bukkit.getPlayerExact(args[2]) : sender instanceof Player p ? p : null;
                if (target == null) {
                    sender.sendMessage(Ui.msg("Spieler nicht gefunden."));
                    return;
                }
                target.getInventory().addItem(CustomItems.create(CustomItems.Type.LECKERLI, 32), CustomItems.create(CustomItems.Type.BALL, 4),
                        CustomItems.create(CustomItems.Type.PFEIFE, 1), CustomItems.create(CustomItems.Type.BUERSTE, 1));
                sender.sendMessage(Ui.msg("Starter-Set an <white>" + target.getName() + "</white> gegeben."));
            }
            case "geben" -> {
                Breed b = args.length > 2 ? Breeds.byId(args[2].toLowerCase(Locale.ROOT)) : null;
                Player target = args.length > 3 ? Bukkit.getPlayerExact(args[3]) : sender instanceof Player p ? p : null;
                if (b == null || target == null) {
                    sender.sendMessage(Ui.msg("Benutzung: /hund admin geben <Rasse> [Spieler]"));
                    return;
                }
                Wolf wolf = target.getWorld().spawn(target.getLocation(), Wolf.class);
                plugin.dogs().makeDog(wolf, b, target, b.name());
                sender.sendMessage(Ui.msg(b.name() + " an <white>" + target.getName() + "</white> gegeben."));
            }
            case "max" -> {
                if (!(sender instanceof Player p)) return;
                Wolf w = nearestOwn(p);
                if (w == null) {
                    sender.sendMessage(Ui.msg("Kein eigener Hund in der Nähe."));
                    return;
                }
                DogData d = new DogData(w);
                for (Skill s : Skill.values()) d.xp(s, Skill.xpForLevel(Skill.MAX_LEVEL));
                d.hunger(100);
                d.mood(100);
                d.energy(100);
                d.bond(100);
                boolean warWelpe = !w.isAdult();
                if (warWelpe) {
                    w.setAdult();
                    w.setAgeLock(false);
                }
                plugin.dogs().applyAttributes(w);
                if (warWelpe) sender.sendMessage(Ui.msg(Ui.esc(d.name()) + " ist jetzt ausgewachsen."));
                plugin.dogs().updateName(w);
                plugin.index().update(w);
                sender.sendMessage(Ui.msg(Ui.esc(d.name()) + " ist jetzt ein Meisterhund (alle Fähigkeiten Lv5)."));
            }
            case "rassen" -> {
                if (!(sender instanceof Player p)) return;
                List<Breed> all = Breeds.all();
                var base = p.getLocation().clone();
                var right = base.getDirection().setY(0).normalize().crossProduct(new org.bukkit.util.Vector(0, 1, 0)).normalize();
                var fwd = base.getDirection().setY(0).normalize();
                for (int i = 0; i < all.size(); i++) {
                    Breed b = all.get(i);
                    var loc = base.clone().add(fwd.clone().multiply(4 + (i / 8) * 3.5)).add(right.clone().multiply((i % 8 - 3.5) * 2.2));
                    loc.setY(p.getWorld().getHighestBlockYAt(loc) + 1);
                    loc.setYaw(base.getYaw() + 180);
                    Wolf wolf = p.getWorld().spawn(loc, Wolf.class);
                    plugin.dogs().makeDog(wolf, b, p, b.name());
                    plugin.behavior().setMode(wolf, DogData.Mode.SITZ);
                    wolf.setCustomNameVisible(true);
                }
                sender.sendMessage(Ui.msg(all.size() + " Rassen als Schaufenster gespawnt. Sie gehören dir – abgeben geht über ihr Menü."));
            }
            default -> help(sender);
        }
    }

    @Override
    public Collection<String> suggest(CommandSourceStack source, String[] args) {
        List<String> out = new ArrayList<>();
        CommandSender sender = source.getSender();
        if (args.length <= 1) {
            out.addAll(List.of("tierheim", "liste", "menu", "rufen", "rufliste", "reiten", "pack", "stop", "hilfe"));
            if (sender.hasPermission("pfotenfreunde.admin")) out.add("admin");
        } else if (args[0].equalsIgnoreCase("admin") && sender.hasPermission("pfotenfreunde.admin")) {
            if (args.length == 2) out.addAll(List.of("items", "geben", "max", "rassen"));
            else if (args.length == 3 && args[1].equalsIgnoreCase("geben")) for (Breed b : Breeds.all()) out.add(b.id());
            else if (args.length >= 3) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        } else if (args[0].equalsIgnoreCase("rufen") && sender instanceof Player p) {
            for (DogIndex.Entry e : plugin.index().of(p.getUniqueId())) out.add(e.name);
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
