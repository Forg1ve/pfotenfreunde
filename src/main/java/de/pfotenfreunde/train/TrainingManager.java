package de.pfotenfreunde.train;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.Tricks;
import de.pfotenfreunde.gui.Ui;
import de.pfotenfreunde.item.CustomItems;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Trainings-Minispiel: Der Hund wartet auf dein Zeichen. Sobald "JETZT!" erscheint,
 * musst du ihm schnell ein Leckerli geben (Rechtsklick auf den Hund oder Taste F).
 * Zu früh oder zu spät = kein Lernerfolg. Schnelle Reaktionen geben Bonus-XP.
 */
public final class TrainingManager {

    private enum State { WAIT, CUE, PAUSE }

    private final class Session {
        final Player player;
        final Wolf wolf;
        final Skill skill;
        final int rounds;
        final BossBar bar;
        int round = 0;
        int hits = 0;
        int perfects = 0;
        double xp = 0;
        State state = State.PAUSE;
        long cueAt;
        long windowMs;
        BukkitTask task;

        Session(Player player, Wolf wolf, Skill skill, int rounds) {
            this.player = player;
            this.wolf = wolf;
            this.skill = skill;
            this.rounds = rounds;
            this.bar = BossBar.bossBar(Ui.mm(""), 0f, BossBar.Color.PINK, BossBar.Overlay.NOTCHED_10);
        }
    }

    private final Pfotenfreunde plugin;
    private final Map<UUID, Session> byPlayer = new HashMap<>();
    private final Map<UUID, Long> cooldown = new HashMap<>();

    public TrainingManager(Pfotenfreunde plugin) {
        this.plugin = plugin;
    }

    public boolean isTraining(Wolf wolf) {
        for (Session s : byPlayer.values()) if (s.wolf.equals(wolf)) return true;
        return false;
    }

    public boolean isTraining(Player player) {
        return byPlayer.containsKey(player.getUniqueId());
    }

    public void start(Player player, Wolf wolf, Skill skill) {
        DogData d = new DogData(wolf);
        String name = Ui.esc(d.name());
        if (isTraining(player) || isTraining(wolf)) {
            player.sendMessage(Ui.msg("Es läuft schon ein Training."));
            return;
        }
        if (d.level(skill) >= Skill.MAX_LEVEL) {
            player.sendMessage(Ui.msg(name + " beherrscht <white>" + skill.displayName + "</white> bereits perfekt!"));
            return;
        }
        if (d.level(skill) >= d.cap(skill)) {
            player.sendMessage(Ui.msg("Trainiere zuerst <#7FD1FF>Gehorsam</#7FD1FF> weiter – sonst hört " + name + " nicht richtig zu."));
            return;
        }
        int cost = plugin.getConfig().getInt("training.energie-kosten", 12);
        if (d.energy() < cost) {
            player.sendMessage(Ui.msg(name + " ist zu müde. <dark_gray>(Energie " + d.energy() + "/" + cost + ")</dark_gray> Lass ihn sitzen und ausruhen."));
            return;
        }
        Long cd = cooldown.get(wolf.getUniqueId());
        if (cd != null && cd > System.currentTimeMillis()) {
            player.sendMessage(Ui.msg(name + " braucht noch <white>" + ((cd - System.currentTimeMillis()) / 1000 + 1) + "s</white> Pause."));
            return;
        }
        if (countTreats(player) == 0) {
            player.sendMessage(Ui.msg("Du brauchst <#E8A55C>Hundeleckerli</#E8A55C> als Belohnung. <dark_gray>(Weizen + Knochenmehl + Fleisch)"));
            return;
        }
        if (wolf.getLocation().distanceSquared(player.getLocation()) > 6 * 6) {
            player.sendMessage(Ui.msg("Geh näher an " + name + " heran."));
            return;
        }
        Session s = new Session(player, wolf, skill, Math.max(3, plugin.getConfig().getInt("training.runden", 5)));
        byPlayer.put(player.getUniqueId(), s);
        wolf.getPathfinder().stopPathfinding();
        wolf.setTarget(null);
        wolf.setSitting(true);
        Tricks.face(wolf, player.getLocation());
        player.showBossBar(s.bar);
        updateBar(s);
        player.showTitle(Title.title(Ui.mm("<" + skill.color + "><b>" + skill.displayName + "</b>"),
                Ui.mm("<gray>Warte auf <white>JETZT!</white> und gib dann schnell ein Leckerli"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1800), Duration.ofMillis(300))));
        player.sendMessage(Ui.msg("Training gestartet: <" + skill.color + ">" + skill.displayName + "</" + skill.color + ">. "
                + "<white>Rechtsklick auf den Hund</white> oder <white>[F]</white>, sobald <green>JETZT!</green> erscheint."));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.2f);
        s.task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> nextRound(s), 50L);
    }

    private void nextRound(Session s) {
        if (!valid(s)) return;
        if (s.round >= s.rounds) {
            finish(s, false);
            return;
        }
        s.round++;
        s.state = State.WAIT;
        updateBar(s);
        s.wolf.setSitting(true);
        Tricks.face(s.wolf, s.player.getLocation());
        s.player.sendActionBar(Ui.mm("<gray>Runde " + s.round + "/" + s.rounds + " <dark_gray>·</dark_gray> <white>Warte auf das Zeichen …"));
        long delay = 25 + ThreadLocalRandom.current().nextInt(45); // 1,25 – 3,5 s
        s.task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> cue(s), delay);
    }

    private void cue(Session s) {
        if (!valid(s)) return;
        DogData d = new DogData(s.wolf);
        s.state = State.CUE;
        s.cueAt = System.currentTimeMillis();
        long window = 950 + 170L * (d.breed().talent(s.skill) - 1) + d.mood() * 3L + d.bond() * 2L;
        s.windowMs = Math.max(650, Math.min(1800, window));
        s.player.showTitle(Title.title(Ui.mm("<#7CFF7A><b>JETZT!</b>"), Ui.mm("<gray>Leckerli geben!"),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(s.windowMs), Duration.ofMillis(150))));
        s.player.playSound(s.player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.6f);
        Tricks.skillCue(plugin, s.wolf, s.skill, s.player);
        long ticks = Math.max(1, s.windowMs / 50);
        s.task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (s.state == State.CUE && valid(s)) miss(s, "<#FF6B6B>Zu langsam!");
        }, ticks);
    }

    /** Eingabe des Spielers (Rechtsklick auf Hund oder F). @return true wenn die Eingabe verbraucht wurde */
    public boolean input(Player player) {
        Session s = byPlayer.get(player.getUniqueId());
        if (s == null) return false;
        if (s.state == State.WAIT) {
            if (s.task != null) s.task.cancel();
            miss(s, "<#FFB36B>Zu früh!");
        } else if (s.state == State.CUE) {
            if (s.task != null) s.task.cancel();
            hit(s, System.currentTimeMillis() - s.cueAt);
        }
        return true;
    }

    public boolean input(Player player, Wolf clicked) {
        Session s = byPlayer.get(player.getUniqueId());
        if (s == null) return false;
        if (!s.wolf.equals(clicked)) return true;
        return input(player);
    }

    private void hit(Session s, long reaction) {
        s.state = State.PAUSE;
        if (!takeTreat(s.player)) {
            s.player.sendMessage(Ui.msg("Keine Leckerli mehr – Training beendet."));
            finish(s, true);
            return;
        }
        DogData d = new DogData(s.wolf);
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
        Location head = s.wolf.getLocation().add(0, s.wolf.getHeight() + 0.2, 0);
        s.wolf.getWorld().spawnParticle(Particle.HEART, head, perfect ? 4 : 2, 0.3, 0.2, 0.3, 0);
        if (perfect) s.wolf.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, head, 8, 0.4, 0.3, 0.4, 0);
        s.wolf.getWorld().playSound(s.wolf.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.6f, 1.4f);
        s.player.playSound(s.player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7f, perfect ? 1.6f : 1.2f);
        s.player.showTitle(Title.title(Ui.mm(perfect ? "<gold><b>Perfekt!</b>" : "<#7CFF7A><b>Gut!</b>"),
                Ui.mm("<gray>" + reaction + " ms"),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(700), Duration.ofMillis(200))));
        updateBar(s);
        s.task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> nextRound(s), 30L);
    }

    private void miss(Session s, String text) {
        s.state = State.PAUSE;
        s.player.showTitle(Title.title(Ui.mm(text), Ui.mm("<gray>Nächstes Mal klappt's"),
                Title.Times.times(Duration.ZERO, Duration.ofMillis(700), Duration.ofMillis(200))));
        s.player.playSound(s.player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.7f);
        s.wolf.getWorld().spawnParticle(Particle.SMOKE, s.wolf.getLocation().add(0, s.wolf.getHeight(), 0), 6, 0.2, 0.1, 0.2, 0.01);
        s.wolf.setSitting(true);
        updateBar(s);
        s.task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> nextRound(s), 30L);
    }

    private boolean valid(Session s) {
        if (!s.player.isOnline() || !s.wolf.isValid() || s.wolf.isDead()) {
            cleanup(s);
            return false;
        }
        if (s.player.getWorld() != s.wolf.getWorld() || s.player.getLocation().distanceSquared(s.wolf.getLocation()) > 10 * 10) {
            s.player.sendMessage(Ui.msg("Du hast dich zu weit entfernt – Training abgebrochen."));
            finish(s, true);
            return false;
        }
        return true;
    }

    private void finish(Session s, boolean aborted) {
        cleanup(s);
        DogData d = new DogData(s.wolf);
        if (s.hits == s.rounds && s.rounds > 0) s.xp *= 1.25;
        int gained = s.xp > 0 ? plugin.dogs().addXp(s.wolf, s.skill, s.xp, true) : 0;
        d.energy(d.energy() - plugin.getConfig().getInt("training.energie-kosten", 12));
        d.hunger(d.hunger() - 2);
        d.bond(d.bond() + (s.hits >= s.rounds / 2 ? 2 : 1));
        d.mood(d.mood() + (s.hits >= s.rounds / 2 ? 3 : -2));
        d.addTraining();
        cooldown.put(s.wolf.getUniqueId(), System.currentTimeMillis() + plugin.getConfig().getInt("training.cooldown-sekunden", 20) * 1000L);
        s.wolf.setSitting(false);
        int lvl = d.level(s.skill);
        int next = Skill.xpForLevel(Math.min(Skill.MAX_LEVEL, lvl + 1));
        String progress = lvl >= Skill.MAX_LEVEL ? "<gold>MAX" : d.xp(s.skill) + "/" + next + " XP";
        String grade = s.hits == s.rounds ? "<gold>Volltreffer-Bonus +25%!</gold> " : "";
        s.player.sendMessage(Ui.msg((aborted ? "Training beendet. " : "Training geschafft! ")
                + "<white>" + s.hits + "/" + s.rounds + "</white> Treffer, <gold>" + s.perfects + "</gold> perfekt. " + grade
                + "<" + s.skill.color + ">+" + gained + " XP " + s.skill.displayName + "</" + s.skill.color + "> <dark_gray>(" + progress + ")"));
        if (s.hits == s.rounds) s.wolf.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, s.wolf.getLocation().add(0, 0.6, 0), 20, 0.3, 0.3, 0.3, 0.2);
        s.player.playSound(s.player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.3f);
        if (s.wolf.isValid()) s.wolf.getWorld().playSound(s.wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.3f);
        plugin.index().update(s.wolf);
    }

    private void cleanup(Session s) {
        if (s.task != null) s.task.cancel();
        byPlayer.remove(s.player.getUniqueId());
        s.player.hideBossBar(s.bar);
    }

    public void stop(Player player) {
        Session s = byPlayer.get(player.getUniqueId());
        if (s != null) finish(s, true);
    }

    public void stopFor(Wolf wolf) {
        for (Session s : byPlayer.values().toArray(new Session[0])) if (s.wolf.equals(wolf)) finish(s, true);
    }

    public void stopAll() {
        for (Session s : byPlayer.values().toArray(new Session[0])) finish(s, true);
    }

    private void updateBar(Session s) {
        DogData d = new DogData(s.wolf);
        s.bar.name(Ui.mm("<" + s.skill.color + "><b>" + s.skill.displayName + "</b></" + s.skill.color + "> <dark_gray>·</dark_gray> <white>"
                + Ui.esc(d.name()) + "</white> <dark_gray>·</dark_gray> <gray>Runde " + Math.max(1, s.round) + "/" + s.rounds
                + " <dark_gray>·</dark_gray> <#7CFF7A>" + s.hits + " ✔"));
        s.bar.progress(Math.max(0f, Math.min(1f, s.round / (float) s.rounds)));
    }

    public static int countTreats(Player player) {
        int n = 0;
        for (ItemStack it : player.getInventory().getContents()) if (CustomItems.is(it, CustomItems.Type.LECKERLI)) n += it.getAmount();
        return n;
    }

    public static boolean takeTreat(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (ItemStack it : contents) {
            if (CustomItems.is(it, CustomItems.Type.LECKERLI)) {
                it.setAmount(it.getAmount() - 1);
                return true;
            }
        }
        return false;
    }
}
