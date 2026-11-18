package de.pfotenfreunde.dog;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.gui.Ui;
import de.pfotenfreunde.train.TrainingManager;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Pflege: streicheln, füttern, bürsten, Kunststücke. */
public final class Care {

    private final Pfotenfreunde plugin;
    private final Map<String, Long> cooldowns = new HashMap<>();

    public Care(Pfotenfreunde plugin) {
        this.plugin = plugin;
    }

    private boolean cooldown(Wolf wolf, String what, long ms) {
        String key = wolf.getUniqueId() + ":" + what;
        long now = System.currentTimeMillis();
        Long until = cooldowns.get(key);
        if (until != null && until > now) return true;
        cooldowns.put(key, now + ms);
        return false;
    }

    private static Location head(Wolf wolf) {
        return wolf.getLocation().add(0, wolf.getHeight() + 0.15, 0);
    }

    public void pet(Player player, Wolf wolf) {
        DogData d = new DogData(wolf);
        if (cooldown(wolf, "pet", 20_000)) {
            player.sendActionBar(Ui.mm("<gray>" + Ui.esc(d.name()) + " genießt noch die letzten Streicheleinheiten."));
            wolf.getWorld().spawnParticle(Particle.HEART, head(wolf), 1, 0.2, 0.1, 0.2, 0);
            return;
        }
        d.mood(d.mood() + 4);
        d.bond(d.bond() + 1);
        wolf.setInterested(true);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> wolf.setInterested(false), 30L);
        wolf.getWorld().spawnParticle(Particle.HEART, head(wolf), 5, 0.35, 0.2, 0.35, 0);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_PANT, 1f, 1.2f);
        player.sendActionBar(Ui.mm("<#FF9DE2>❤ <white>" + Ui.esc(d.name()) + "</white> <gray>wedelt mit dem Schwanz. <dark_gray>(Laune +4, Bindung +1)"));
    }

    /** Füttert mit einem Leckerli aus dem Inventar. */
    public boolean feedTreat(Player player, Wolf wolf) {
        DogData d = new DogData(wolf);
        if (d.hunger() >= 98) {
            player.sendActionBar(Ui.mm("<gray>" + Ui.esc(d.name()) + " ist pappsatt."));
            return false;
        }
        if (!TrainingManager.takeTreat(player)) {
            player.sendMessage(Ui.msg("Du hast keine <#E8A55C>Hundeleckerli</#E8A55C>. <dark_gray>(Weizen + Knochenmehl + Fleisch)"));
            return false;
        }
        d.hunger(d.hunger() + 12);
        d.mood(d.mood() + 3);
        if (!cooldown(wolf, "treat-bond", 60_000)) d.bond(d.bond() + 1);
        wolf.getWorld().spawnParticle(Particle.HEART, head(wolf), 2, 0.3, 0.2, 0.3, 0);
        wolf.getWorld().spawnParticle(Particle.ITEM, head(wolf), 6, 0.15, 0.1, 0.15, 0.03, ItemStack.of(org.bukkit.Material.COOKIE));
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.8f, 1.3f);
        player.sendActionBar(Ui.mm("<#E8A55C>Mampf! <gray>Hunger " + Ui.bar(d.hunger(), 100, 10, Ui.statColor(d.hunger()))));
        return true;
    }

    /** Füttert mit normalem Fleisch aus der Hand (Vanilla heilt zusätzlich). */
    public void feedMeat(Wolf wolf, int nutrition) {
        DogData d = new DogData(wolf);
        d.hunger(d.hunger() + nutrition * 3);
        d.mood(d.mood() + 1);
    }

    public void brush(Player player, Wolf wolf) {
        DogData d = new DogData(wolf);
        if (cooldown(wolf, "brush", 15_000)) {
            player.sendActionBar(Ui.mm("<gray>Das Fell von " + Ui.esc(d.name()) + " glänzt schon."));
            return;
        }
        d.mood(d.mood() + 6);
        d.bond(d.bond() + 1);
        Location l = wolf.getLocation().add(0, wolf.getHeight() * 0.6, 0);
        wolf.getWorld().spawnParticle(Particle.WHITE_ASH, l, 30, 0.4, 0.25, 0.4, 0.02);
        wolf.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, l, 6, 0.4, 0.25, 0.4, 0);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ITEM_BRUSH_BRUSHING_GENERIC, 1f, 1.2f);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_PANT, 0.8f, 1.3f);
        player.sendActionBar(Ui.mm("<#C68650>Bürste, bürste … <gray>Laune " + Ui.bar(d.mood(), 100, 10, Ui.statColor(d.mood()))));
    }

    public void trick(Player player, Wolf wolf, Tricks.Trick trick) {
        DogData d = new DogData(wolf);
        if (d.level(Skill.KUNSTSTUECKE) < trick.level) {
            player.sendMessage(Ui.msg("Dafür braucht " + Ui.esc(d.name()) + " <#FF9DE2>Kunststücke Lv" + trick.level + "</#FF9DE2>."));
            return;
        }
        if (cooldown(wolf, "trick", 4_000)) return;
        if (d.energy() < 2) {
            player.sendMessage(Ui.msg(Ui.esc(d.name()) + " ist zu müde für Kunststücke."));
            return;
        }
        d.energy(d.energy() - 2);
        d.mood(d.mood() + 3);
        if (!cooldown(wolf, "trick-xp", 30_000)) plugin.dogs().addXp(wolf, Skill.KUNSTSTUECKE, 3, true);
        player.closeInventory();
        Tricks.perform(plugin, wolf, player, trick);
        player.sendActionBar(Ui.mm("<#FF9DE2>" + trick.displayName + "! <gray>" + trick.description));
    }

    // ------------------------------------------------------------------ Beruhigen

    /** Hund → (Spieler → beruhigt bis). Solange greift der Hund diesen Spieler nicht von sich aus an. */
    private final Map<UUID, Map<UUID, Long>> calmed = new HashMap<>();

    public boolean isAngryAtPlayer(Wolf wolf) {
        return wolf.getTarget() instanceof Player || wolf.isAngry();
    }

    /** Darf der angegriffene Spieler selbst den Hund beruhigen? (config) */
    public boolean mayCalmAsVictim(Wolf wolf, Player player) {
        return plugin.getConfig().getBoolean("beruhigen.angegriffener-darf-beruhigen", true)
                && wolf.getTarget() instanceof Player t && t.getUniqueId().equals(player.getUniqueId());
    }

    public boolean isCalmedTowards(Wolf wolf, Player player) {
        Map<UUID, Long> m = calmed.get(wolf.getUniqueId());
        if (m == null) return false;
        Long until = m.get(player.getUniqueId());
        if (until == null) return false;
        if (until < System.currentTimeMillis()) {
            m.remove(player.getUniqueId());
            return false;
        }
        return true;
    }

    public void forgetCalm(UUID dog, UUID player) {
        Map<UUID, Long> m = calmed.get(dog);
        if (m != null) m.remove(player);
    }

    public void calm(Player player, Wolf wolf) {
        DogData d = new DogData(wolf);
        if (!TrainingManager.takeTreat(player)) {
            player.sendMessage(Ui.msg("Du brauchst ein <#E8A55C>Hundeleckerli</#E8A55C>, um " + Ui.esc(d.name()) + " zu beruhigen."));
            return;
        }
        LivingEntityHolder target = new LivingEntityHolder(wolf.getTarget());
        long seconds = Math.max(5, plugin.getConfig().getInt("beruhigen.sekunden", 60));
        if (target.player != null) {
            calmed.computeIfAbsent(wolf.getUniqueId(), k -> new HashMap<>())
                    .put(target.player.getUniqueId(), System.currentTimeMillis() + seconds * 1000);
        }
        wolf.setTarget(null);
        wolf.setAngry(false);
        wolf.getPathfinder().stopPathfinding();
        d.hunger(d.hunger() + 6);
        d.mood(d.mood() + 2);
        Location h = head(wolf);
        wolf.getWorld().spawnParticle(Particle.HEART, h, 4, 0.3, 0.2, 0.3, 0);
        wolf.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, h, 8, 0.4, 0.3, 0.4, 0);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.8f, 1.2f);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_WHINE, 0.9f, 1.3f);
        String who = target.player == null ? "" : " und lässt <white>" + Ui.esc(target.player.getName()) + "</white> in Ruhe";
        player.sendActionBar(Ui.mm("<#7CFF7A>" + Ui.esc(d.name()) + " hat sich beruhigt" + who + "."));
        Player owner = DogManager.owner(wolf);
        if (owner != null && !owner.equals(player)) {
            owner.sendMessage(Ui.msg("<white>" + Ui.esc(player.getName()) + "</white> hat " + Ui.esc(d.name()) + " mit einem Leckerli beruhigt."));
        }
    }

    private record LivingEntityHolder(Player player) {
        LivingEntityHolder(org.bukkit.entity.LivingEntity e) {
            this(e instanceof Player p ? p : null);
        }
    }

    public void forget(UUID dog) {
        cooldowns.keySet().removeIf(k -> k.startsWith(dog.toString()));
        calmed.remove(dog);
    }
}
