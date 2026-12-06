package de.pfotenfreunde.train;

import de.pfotenfreunde.Config;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.DogBrain;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.dog.Tricks;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Trainings-Minispiel: Der Hund wartet auf dein Zeichen. Sobald "JETZT!" erscheint,
 * musst du ihm schnell ein Leckerli geben (Rechtsklick auf den Hund oder Taste F).
 * Zu früh oder zu spät = kein Lernerfolg. Schnelle Reaktionen geben Bonus-XP.
 */
public final class Training {

    private enum State { WAIT, CUE, PAUSE }

    private static final class Session {
        final ServerPlayer player;
        final DogEntity dog;
        final Skill skill;
        final int rounds;
        final ServerBossEvent bar;
        int round = 0;
        int hits = 0;
        int perfects = 0;
        double xp = 0;
        State state = State.PAUSE;
        long cueAt;
        long windowMs;
        /** Erhöht sich bei jedem Schritt; geplante Aufgaben mit alter Nummer verfallen. */
        int step;

        Session(ServerPlayer player, DogEntity dog, Skill skill, int rounds) {
            this.player = player;
            this.dog = dog;
            this.skill = skill;
            this.rounds = rounds;
            this.bar = new ServerBossEvent(Ui.mm(""), BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.NOTCHED_10);
        }
    }

    private static final Map<UUID, Session> BY_PLAYER = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    private Training() {
    }

    public static boolean isTraining(DogEntity dog) {
        for (Session s : BY_PLAYER.values()) if (s.dog == dog || s.dog.getUUID().equals(dog.getUUID())) return true;
        return false;
    }

    public static boolean isTraining(ServerPlayer player) {
        return BY_PLAYER.containsKey(player.getUUID());
    }

    public static void start(ServerPlayer player, DogEntity dog, Skill skill) {
        DogData d = dog.data();
        String name = Ui.esc(d.name());
        if (isTraining(player) || isTraining(dog)) {
            Ui.send(player, "Es läuft schon ein Training.");
            return;
        }
        if (dog.isVehicle()) {
            Ui.send(player, "Steig erst ab.");
            return;
        }
        if (d.level(skill) >= Skill.MAX_LEVEL) {
            Ui.send(player, name + " beherrscht <white>" + skill.displayName + "</white> bereits perfekt!");
            return;
        }
        if (d.level(skill) >= d.cap(skill)) {
            Ui.send(player, "Trainiere zuerst <#7FD1FF>Gehorsam</#7FD1FF> weiter – sonst hört " + name + " nicht richtig zu.");
            return;
        }
        int cost = Config.TRAINING_ENERGIE.get();
        if (d.energy() < cost) {
            Ui.send(player, name + " ist zu müde. <dark_gray>(Energie " + d.energy() + "/" + cost + ")</dark_gray> Lass ihn sitzen und ausruhen.");
            return;
        }
        Long cd = COOLDOWN.get(dog.getUUID());
        if (cd != null && cd > System.currentTimeMillis()) {
            Ui.send(player, name + " braucht noch <white>" + ((cd - System.currentTimeMillis()) / 1000 + 1) + "s</white> Pause.");
            return;
        }
        if (PfotenItems.countTreats(player) == 0) {
            Ui.send(player, "Du brauchst <#E8A55C>Hundeleckerli</#E8A55C> als Belohnung. <dark_gray>(Weizen + Knochenmehl + Fleisch)");
            return;
        }
        if (dog.distanceToSqr(player) > 6 * 6 + dog.getBbWidth() * 2) {
            Ui.send(player, "Geh näher an " + name + " heran.");
            return;
        }
        Session s = new Session(player, dog, skill, Math.max(3, Config.TRAINING_RUNDEN.get()));
        BY_PLAYER.put(player.getUUID(), s);
        dog.getNavigation().stop();
        dog.setTarget(null);
        DogBrain.sit(dog, true);
        Tricks.face(dog, player.position());
        s.bar.addPlayer(player);
        updateBar(s);
        Ui.title(player, "<" + skill.color + "><b>" + skill.displayName + "</b>",
                "<gray>Warte auf <white>JETZT!</white> und gib dann schnell ein Leckerli", 4, 36, 6);
        Ui.send(player, "Training gestartet: <" + skill.color + ">" + skill.displayName + "</" + skill.color + ">. "
                + "<white>Rechtsklick auf den Hund</white> oder <white>[F]</white>, sobald <green>JETZT!</green> erscheint.");
        Fx.ping(player, SoundEvents.NOTE_BLOCK_CHIME, 1f, 1.2f);
        schedule(s, 50, () -> nextRound(s));
    }

    private static void schedule(Session s, int ticks, Runnable r) {
        int step = ++s.step;
        Fx.later(ticks, () -> {
            if (s.step == step && BY_PLAYER.get(s.player.getUUID()) == s) r.run();
        });
    }

    private static void nextRound(Session s) {
        if (!valid(s)) return;
        if (s.round >= s.rounds) {
            finish(s, false);
            return;
        }
        s.round++;
        s.state = State.WAIT;
        updateBar(s);
        DogBrain.sit(s.dog, true);
        Tricks.face(s.dog, s.player.position());
        Ui.bar(s.player, "<gray>Runde " + s.round + "/" + s.rounds + " <dark_gray>·</dark_gray> <white>Warte auf das Zeichen …");
        int delay = 25 + ThreadLocalRandom.current().nextInt(45); // 1,25 – 3,5 s
        schedule(s, delay, () -> cue(s));
    }

    private static void cue(Session s) {
        if (!valid(s)) return;
        DogData d = s.dog.data();
        s.state = State.CUE;
        s.cueAt = System.currentTimeMillis();
        long window = 950 + 170L * (s.dog.breed().talent(s.skill) - 1) + d.mood() * 3L + d.bond() * 2L;
        s.windowMs = Math.max(650, Math.min(1800, window));
        Ui.title(s.player, "<#7CFF7A><b>JETZT!</b>", "<gray>Leckerli geben!", 0, (int) (s.windowMs / 50), 3);
        Fx.ping(s.player, SoundEvents.NOTE_BLOCK_PLING, 1f, 1.6f);
        Tricks.skillCue(s.dog, s.skill);
        int ticks = (int) Math.max(1, s.windowMs / 50);
        schedule(s, ticks, () -> {
            if (s.state == State.CUE && valid(s)) miss(s, "<#FF6B6B>Zu langsam!");
        });
    }

    /** Eingabe des Spielers (Rechtsklick auf Hund oder F). @return true wenn die Eingabe verbraucht wurde */
    public static boolean input(ServerPlayer player) {
        Session s = BY_PLAYER.get(player.getUUID());
        if (s == null) return false;
        if (s.state == State.WAIT) {
            miss(s, "<#FFB36B>Zu früh!");
        } else if (s.state == State.CUE) {
            hit(s, System.currentTimeMillis() - s.cueAt);
        }
        return true;
    }

    public static boolean input(ServerPlayer player, DogEntity clicked) {
        Session s = BY_PLAYER.get(player.getUUID());
        if (s == null) return false;
        if (!s.dog.getUUID().equals(clicked.getUUID())) return true;
        return input(player);
    }

    private static void hit(Session s, long reaction) {
        s.state = State.PAUSE;
        if (!PfotenItems.takeTreat(s.player)) {
            Ui.send(s.player, "Keine Leckerli mehr – Training beendet.");
            finish(s, true);
            return;
        }
        DogData d = s.dog.data();
        boolean perfect = reaction < s.windowMs * 0.45;
        double xp = 14;
        if (d.mood() < 30) xp *= 0.6;
        if (d.hunger() < 20) xp *= 0.5;
        if (perfect) xp *= 1.5;
        s.xp += xp;
        s.hits++;
        if (perfect) s.perfects++;
        d.hunger(d.hunger() + 2);
        d.mood(d.mood() + 1);
        double top = s.dog.getBbHeight() + 0.2;
        Fx.particle(s.dog, ParticleTypes.HEART, top, perfect ? 4 : 2, 0.3, 0);
        if (perfect) Fx.particle(s.dog, ParticleTypes.HAPPY_VILLAGER, top, 8, 0.4, 0);
        Fx.sound(s.dog, SoundEvents.GENERIC_EAT, 0.6f, 1.4f);
        Fx.ping(s.player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f, perfect ? 1.6f : 1.2f);
        Ui.title(s.player, perfect ? "<gold><b>Perfekt!</b>" : "<#7CFF7A><b>Gut!</b>", "<gray>" + reaction + " ms", 0, 14, 4);
        updateBar(s);
        schedule(s, 30, () -> nextRound(s));
    }

    private static void miss(Session s, String text) {
        s.state = State.PAUSE;
        Ui.title(s.player, text, "<gray>Nächstes Mal klappt's", 0, 14, 4);
        Fx.ping(s.player, SoundEvents.NOTE_BLOCK_BASS, 1f, 0.7f);
        Fx.particle(s.dog, ParticleTypes.SMOKE, s.dog.getBbHeight(), 6, 0.2, 0.01);
        DogBrain.sit(s.dog, true);
        updateBar(s);
        schedule(s, 30, () -> nextRound(s));
    }

    private static boolean valid(Session s) {
        if (s.player.hasDisconnected() || !s.dog.isAlive()) {
            cleanup(s);
            return false;
        }
        if (s.player.level() != s.dog.level() || s.player.distanceToSqr(s.dog) > 10 * 10 + s.dog.getBbWidth() * 2) {
            Ui.send(s.player, "Du hast dich zu weit entfernt – Training abgebrochen.");
            finish(s, true);
            return false;
        }
        return true;
    }

    private static void finish(Session s, boolean aborted) {
        cleanup(s);
        if (!s.dog.isAlive()) return;
        DogData d = s.dog.data();
        if (s.hits == s.rounds && s.rounds > 0) s.xp *= 1.25;
        int gained = s.xp > 0 ? Dogs.addXp(s.dog, s.skill, s.xp, true) : 0;
        d.energy(d.energy() - Config.TRAINING_ENERGIE.get());
        d.hunger(d.hunger() - 2);
        d.bond(d.bond() + (s.hits >= s.rounds / 2 ? 2 : 1));
        d.mood(d.mood() + (s.hits >= s.rounds / 2 ? 3 : -2));
        d.addTraining();
        COOLDOWN.put(s.dog.getUUID(), System.currentTimeMillis() + Config.TRAINING_COOLDOWN.get() * 1000L);
        if (d.mode() != DogData.Mode.SITZ) DogBrain.sit(s.dog, false);
        int lvl = d.level(s.skill);
        int next = Skill.xpForLevel(Math.min(Skill.MAX_LEVEL, lvl + 1));
        String progress = lvl >= Skill.MAX_LEVEL ? "<gold>MAX" : d.xp(s.skill) + "/" + next + " XP";
        String grade = s.hits == s.rounds ? "<gold>Volltreffer-Bonus +25%!</gold> " : "";
        if (!s.player.hasDisconnected()) {
            Ui.send(s.player, (aborted ? "Training beendet. " : "Training geschafft! ")
                    + "<white>" + s.hits + "/" + s.rounds + "</white> Treffer, <gold>" + s.perfects + "</gold> perfekt. " + grade
                    + "<" + s.skill.color + ">+" + gained + " XP " + s.skill.displayName + "</" + s.skill.color + "> <dark_gray>(" + progress + ")");
            Fx.ping(s.player, SoundEvents.PLAYER_LEVELUP, 0.6f, 1.3f);
        }
        if (s.hits == s.rounds) Fx.particle(s.dog, ParticleTypes.TOTEM_OF_UNDYING, 0.6, 20, 0.3, 0.2);
        Fx.sound(s.dog, SoundEvents.WOLF_AMBIENT, 1f, 1.3f);
        PfotenData.get().update(s.dog);
    }

    private static void cleanup(Session s) {
        s.step++;
        BY_PLAYER.remove(s.player.getUUID());
        s.bar.removeAllPlayers();
    }

    public static void stop(ServerPlayer player) {
        Session s = BY_PLAYER.get(player.getUUID());
        if (s != null) finish(s, true);
    }

    public static void stopFor(DogEntity dog) {
        for (Session s : BY_PLAYER.values().toArray(new Session[0])) if (s.dog.getUUID().equals(dog.getUUID())) finish(s, true);
    }

    public static void stopAll() {
        for (Session s : BY_PLAYER.values().toArray(new Session[0])) cleanup(s);
        COOLDOWN.clear();
    }

    private static void updateBar(Session s) {
        DogData d = s.dog.data();
        s.bar.setName(Ui.mm("<" + s.skill.color + "><b>" + s.skill.displayName + "</b></" + s.skill.color + "> <dark_gray>·</dark_gray> <white>"
                + Ui.esc(d.name()) + "</white> <dark_gray>·</dark_gray> <gray>Runde " + Math.max(1, s.round) + "/" + s.rounds
                + " <dark_gray>·</dark_gray> <#7CFF7A>" + s.hits + " ✔"));
        s.bar.setProgress(Math.max(0f, Math.min(1f, s.round / (float) s.rounds)));
    }
}
