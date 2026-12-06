package de.pfotenfreunde.cmd;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.DogBrain;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.gui.AdoptMenu;
import de.pfotenfreunde.gui.CallMenu;
import de.pfotenfreunde.gui.DogMenu;
import de.pfotenfreunde.gui.MyDogsMenu;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.train.Training;
import de.pfotenfreunde.util.Ui;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** /hund – Hauptbefehl der Mod. */
public final class HundCommand {

    /** Angebote nach dem Zähmen: Wolf → (Spieler, gültig bis). */
    private record Offer(UUID player, long until) {
    }

    private static final Map<UUID, Offer> OFFERS = new HashMap<>();

    private HundCommand() {
    }

    public static void offer(UUID wolf, UUID player) {
        OFFERS.put(wolf, new Offer(player, System.currentTimeMillis() + 10 * 60_000));
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("hund")
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (PfotenData.get().count(p.getUUID()) == 0) new AdoptMenu(p).open();
                    else new MyDogsMenu(p).open();
                    return 1;
                })
                .then(Commands.literal("tierheim").executes(c -> open(c, "tierheim")))
                .then(Commands.literal("liste").executes(c -> open(c, "liste")))
                .then(Commands.literal("menu").executes(c -> open(c, "menu")))
                .then(Commands.literal("rufliste").executes(c -> open(c, "rufliste")))
                .then(Commands.literal("reiten").executes(c -> open(c, "reiten")))
                .then(Commands.literal("stop").executes(c -> {
                    Training.stop(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("hilfe").executes(c -> {
                    help(c.getSource());
                    return 1;
                }))
                .then(Commands.literal("rufen")
                        .executes(c -> call(c, null))
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .suggests((c, b) -> {
                                    ServerPlayer p = c.getSource().getPlayer();
                                    if (p != null) for (PfotenData.Entry e : PfotenData.get().of(p.getUUID())) b.suggest(e.name);
                                    return b.buildFuture();
                                })
                                .executes(c -> call(c, StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("umwandeln")
                        .then(Commands.argument("wolf", StringArgumentType.word()).executes(HundCommand::convert)))
                .then(Commands.literal("admin").requires(s -> s.hasPermission(2))
                        .executes(c -> {
                            help(c.getSource());
                            return 1;
                        })
                        .then(Commands.literal("items")
                                .executes(c -> items(c, c.getSource().getPlayerOrException()))
                                .then(Commands.argument("spieler", EntityArgument.player())
                                        .executes(c -> items(c, EntityArgument.getPlayer(c, "spieler")))))
                        .then(Commands.literal("geben")
                                .then(Commands.argument("rasse", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Breeds.all().stream().map(Breed::id), b))
                                        .executes(c -> give(c, c.getSource().getPlayerOrException()))
                                        .then(Commands.argument("spieler", EntityArgument.player())
                                                .executes(c -> give(c, EntityArgument.getPlayer(c, "spieler"))))))
                        .then(Commands.literal("max").executes(HundCommand::max))
                        .then(Commands.literal("rassen").executes(HundCommand::showcase)));
        d.register(root);
    }

    private static int open(CommandContext<CommandSourceStack> c, String what) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        switch (what) {
            case "tierheim" -> new AdoptMenu(p).open();
            case "liste" -> new MyDogsMenu(p).open();
            case "rufliste" -> new CallMenu(p).open();
            case "menu", "reiten" -> {
                DogEntity near = nearestOwn(p);
                if (near == null) Ui.send(p, "Kein eigener Hund in der Nähe.");
                else if (what.equals("menu")) new DogMenu(p, near).open();
                else DogBrain.toggleRide(p, near);
            }
            default -> help(c.getSource());
        }
        return 1;
    }

    private static int call(CommandContext<CommandSourceStack> c, String name) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        int n = 0;
        for (PfotenData.Entry e : PfotenData.get().of(p.getUUID())) {
            if (name != null && !e.name.equalsIgnoreCase(name)) continue;
            if (name == null && !e.callable) continue;
            Dogs.call(p, e, () -> Ui.send(p, Ui.esc(e.name) + " wurde nicht gefunden."));
            n++;
        }
        Ui.send(p, n == 0 ? "Kein passender Hund gefunden." : n + " Hund(e) gerufen.");
        return n;
    }

    /** Nach dem Zähmen: aus dem Wolf einen Rassehund machen (nur der eigene, gerade gezähmte Wolf). */
    private static int convert(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        UUID id;
        try {
            id = UUID.fromString(StringArgumentType.getString(c, "wolf"));
        } catch (IllegalArgumentException e) {
            Ui.send(p, "Ungültiger Wolf.");
            return 0;
        }
        Offer o = OFFERS.get(id);
        if (o == null || !o.player.equals(p.getUUID()) || o.until < System.currentTimeMillis()) {
            Ui.send(p, "Dieses Angebot ist abgelaufen.");
            return 0;
        }
        Entity e = p.serverLevel().getEntity(id);
        if (!(e instanceof Wolf wolf) || wolf instanceof DogEntity || !p.getUUID().equals(wolf.getOwnerUUID()) || !wolf.isAlive()) {
            Ui.send(p, "Der Wolf ist nicht (mehr) hier.");
            return 0;
        }
        if (!Dogs.canTakeAnotherDog(p)) {
            Ui.send(p, "Du hast schon die maximale Anzahl Hunde.");
            return 0;
        }
        OFFERS.remove(id);
        convert(p, wolf);
        return 1;
    }

    public static void convert(ServerPlayer p, Wolf wolf) {
        Breed breed = Dogs.randomBreed();
        DogEntity dog = Dogs.convert(p, wolf, breed);
        if (dog == null) return;
        Ui.send(p, "Dein Wolf entpuppt sich als <" + breed.textColor() + ">" + breed.name() + "</"
                + breed.textColor() + ">! <white>Schleichen + Rechtsklick</white> öffnet sein Menü.");
    }

    private static int items(CommandContext<CommandSourceStack> c, ServerPlayer target) {
        Dogs.give(target, new ItemStack(PfotenItems.LECKERLI.get(), 32));
        Dogs.give(target, new ItemStack(PfotenItems.BALL.get(), 4));
        Dogs.give(target, new ItemStack(PfotenItems.PFEIFE.get()));
        Dogs.give(target, new ItemStack(PfotenItems.BUERSTE.get()));
        c.getSource().sendSuccess(() -> Ui.msg("Starter-Set an <white>" + target.getGameProfile().getName() + "</white> gegeben."), true);
        return 1;
    }

    private static int give(CommandContext<CommandSourceStack> c, ServerPlayer target) {
        Breed b = Breeds.byId(StringArgumentType.getString(c, "rasse").toLowerCase(Locale.ROOT));
        if (b == null) {
            c.getSource().sendFailure(Ui.msg("Unbekannte Rasse. Benutzung: /hund admin geben <Rasse> [Spieler]"));
            return 0;
        }
        Dogs.spawn(target, b, b.name(), false, target.position());
        c.getSource().sendSuccess(() -> Ui.msg(b.name() + " an <white>" + target.getGameProfile().getName() + "</white> gegeben."), true);
        return 1;
    }

    private static int max(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        DogEntity w = nearestOwn(p);
        if (w == null) {
            Ui.send(p, "Kein eigener Hund in der Nähe.");
            return 0;
        }
        DogData d = w.data();
        for (Skill s : Skill.values()) d.xp(s, Skill.xpForLevel(Skill.MAX_LEVEL));
        d.hunger(100);
        d.mood(100);
        d.energy(100);
        d.bond(100);
        if (w.isBaby()) {
            w.setAge(0);
            Ui.send(p, Ui.esc(d.name()) + " ist jetzt ausgewachsen.");
        }
        w.applyAttributes();
        w.setHealth(w.getMaxHealth());
        w.updateName();
        PfotenData.get().update(w);
        Ui.send(p, Ui.esc(d.name()) + " ist jetzt ein Meisterhund (alle Fähigkeiten Lv5).");
        return 1;
    }

    private static int showcase(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        List<Breed> all = Breeds.all();
        Vec3 look = p.getLookAngle();
        Vec3 fwd = new Vec3(look.x, 0, look.z);
        fwd = fwd.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : fwd.normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        for (int i = 0; i < all.size(); i++) {
            Breed b = all.get(i);
            Vec3 pos = p.position().add(fwd.scale(4 + (i / 8) * 3.5)).add(right.scale((i % 8 - 3.5) * 2.2));
            int y = p.serverLevel().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(pos.x), (int) Math.floor(pos.z));
            DogEntity dog = Dogs.spawn(p, b, b.name(), false, new Vec3(pos.x, y, pos.z));
            if (dog == null) continue;
            DogBrain.setMode(dog, DogData.Mode.SITZ);
            dog.setCustomNameVisible(true);
        }
        Ui.send(p, all.size() + " Rassen als Schaufenster gespawnt. Sie gehören dir – abgeben geht über ihr Menü.");
        return all.size();
    }

    private static DogEntity nearestOwn(ServerPlayer p) {
        DogEntity best = null;
        double bestDist = 16 * 16;
        for (DogEntity w : Dogs.loadedDogs(p.getUUID())) {
            if (w.level() != p.level()) continue;
            double d = w.distanceToSqr(p);
            if (d < bestDist) {
                best = w;
                bestDist = d;
            }
        }
        return best;
    }

    private static void help(CommandSourceStack s) {
        s.sendSystemMessage(Ui.mm(Ui.PREFIX + "<white>Befehle"));
        s.sendSystemMessage(Ui.mm(" <#FFD36B>/hund</#FFD36B> <gray>– Meine Hunde bzw. Tierheim"));
        s.sendSystemMessage(Ui.mm(" <#FFD36B>/hund tierheim</#FFD36B> <gray>– Hund adoptieren"));
        s.sendSystemMessage(Ui.mm(" <#FFD36B>/hund menu</#FFD36B> <gray>– Menü des nächsten Hundes"));
        s.sendSystemMessage(Ui.mm(" <#FFD36B>/hund rufen [Name]</#FFD36B> <gray>– Hunde zu dir rufen"));
        s.sendSystemMessage(Ui.mm(" <#FFD36B>/hund rufliste</#FFD36B> <gray>– festlegen, welche Hunde gerufen werden"));
        s.sendSystemMessage(Ui.mm(" <#FFD36B>/hund stop</#FFD36B> <gray>– Training abbrechen"));
        s.sendSystemMessage(Ui.mm(" <#FFB35C>/hund reiten</#FFB35C> <gray>– Reitmodus des nächsten Hundes an/aus"));
        if (s.hasPermission(2)) {
            s.sendSystemMessage(Ui.mm(" <#FF8A8A>/hund admin items [Spieler]</#FF8A8A> <gray>– Starter-Set"));
            s.sendSystemMessage(Ui.mm(" <#FF8A8A>/hund admin geben <Rasse> [Spieler]</#FF8A8A> <gray>– Hund schenken"));
            s.sendSystemMessage(Ui.mm(" <#FF8A8A>/hund admin max</#FF8A8A> <gray>– nächsten eigenen Hund maximieren"));
            s.sendSystemMessage(Ui.mm(" <#FF8A8A>/hund admin rassen</#FF8A8A> <gray>– alle Rassen nebeneinander spawnen"));
        }
    }
}
