package de.pfotenfreunde.dog;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.gui.Ui;
import org.bukkit.Bukkit;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Reitmodus: Der Hund wächst auf Reitgröße, der Besitzer kann aufsitzen
 * und ihn mit WASD lenken (Leertaste = Sprung, Sprinten = schneller, Schleichen = absteigen).
 */
public final class RideManager implements Listener {

    private final Pfotenfreunde plugin;
    /** Reiter, die gerade abgestiegen sind: kein Fallschaden bis zur Landung (max. 15 s). */
    private final Map<UUID, Long> safeLanding = new HashMap<>();

    public RideManager(Pfotenfreunde plugin) {
        this.plugin = plugin;
    }

    public static double rideScale(Breed b) {
        return Math.min(3.4, Math.max(2.3, b.scale() * 2.3));
    }

    public void start() {
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                long now = System.currentTimeMillis();
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p.getVehicle() instanceof Wolf w && DogData.isDog(w) && new DogData(w).ride()) {
                        p.setFallDistance(0);
                        steer(p, w, tick);
                        continue;
                    }
                    Long until = safeLanding.get(p.getUniqueId());
                    if (until == null) continue;
                    // gelandet (ein paar Ticks Puffer) oder Schutz abgelaufen
                    if (now > until || (p.isOnGround() && now > until - 14_000L) || p.isInWater()) safeLanding.remove(p.getUniqueId());
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // ------------------------------------------------------------------ Modus an/aus

    public void toggle(Player player, Wolf wolf) {
        DogData d = new DogData(wolf);
        if (d.ride()) {
            disable(wolf, player);
            return;
        }
        if (!wolf.isAdult()) {
            player.sendMessage(Ui.msg("Welpen sind noch zu klein zum Reiten – warte, bis " + Ui.esc(d.name()) + " ausgewachsen ist."));
            return;
        }
        int need = plugin.getConfig().getInt("reiten.min-gehorsam", 1);
        if (d.level(Skill.GEHORSAM) < need) {
            player.sendMessage(Ui.msg("Für den Reitmodus braucht " + Ui.esc(d.name()) + " <#7FD1FF>Gehorsam Lv" + need + "</#7FD1FF>."));
            return;
        }
        d.ride(true);
        plugin.behavior().setMode(wolf, DogData.Mode.FOLGEN);
        wolf.setSitting(false);
        growTo(wolf, rideScale(d.breed()), true);
        player.sendMessage(Ui.msg(Ui.esc(d.name()) + " wächst zu voller Größe! <white>Rechtsklick</white> zum Aufsitzen, "
                + "<white>WASD</white> lenken, <white>Leertaste</white> springen, <white>Sprinten</white> = schneller, <white>Schleichen</white> = absteigen."));
    }

    public void disable(Wolf wolf, Player notify) {
        DogData d = new DogData(wolf);
        d.ride(false);
        for (Entity passenger : wolf.getPassengers()) {
            protectLanding(passenger);
            wolf.removePassenger(passenger);
        }
        wolf.setAware(true);
        growTo(wolf, d.breed().scale(), false);
        if (notify != null) notify.sendMessage(Ui.msg(Ui.esc(d.name()) + " ist wieder normal groß."));
    }

    /** Sanftes Wachsen/Schrumpfen über ~1,5 Sekunden. */
    private void growTo(Wolf wolf, double target, boolean up) {
        AttributeInstance scale = wolf.getAttribute(Attribute.SCALE);
        if (scale == null) return;
        double start = scale.getBaseValue();
        Location l = wolf.getLocation();
        wolf.getWorld().playSound(l, Sound.ENTITY_WOLF_GROWL, 1.2f, up ? 0.5f : 1.3f);
        if (up) wolf.getWorld().playSound(l, Sound.ENTITY_RAVAGER_ROAR, 0.5f, 1.4f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!wolf.isValid()) {
                    cancel();
                    return;
                }
                t++;
                double k = Math.min(1, t / 30.0);
                double eased = 1 - Math.pow(1 - k, 3);
                scale.setBaseValue(start + (target - start) * eased);
                Location c = wolf.getLocation().add(0, wolf.getHeight() / 2, 0);
                if (t % 3 == 0) wolf.getWorld().spawnParticle(up ? Particle.CLOUD : Particle.WHITE_ASH, c, 8,
                        wolf.getWidth() / 2, wolf.getHeight() / 3, wolf.getWidth() / 2, 0.02);
                if (k >= 1) {
                    if (up) {
                        wolf.getWorld().spawnParticle(Particle.EXPLOSION, c, 1);
                        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_GROWL, 1f, 0.6f);
                    }
                    plugin.dogs().applyAttributes(wolf);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ------------------------------------------------------------------ Aufsitzen und Lenken

    public boolean tryMount(Player player, Wolf wolf) {
        DogData d = new DogData(wolf);
        if (!d.ride() || !wolf.getPassengers().isEmpty()) return false;
        wolf.setSitting(false);
        wolf.setTarget(null);
        wolf.getPathfinder().stopPathfinding();
        wolf.setAware(false); // keine eigenen Ziele/Wege, Physik bleibt aktiv
        wolf.addPassenger(player);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_HORSE_SADDLE, 0.8f, 0.8f);
        player.sendActionBar(Ui.mm("<#9CFF8A>WASD</#9CFF8A> <gray>lenken ·</gray> <#9CFF8A>Leertaste</#9CFF8A> <gray>springen ·</gray> "
                + "<#9CFF8A>Sprinten</#9CFF8A> <gray>schneller ·</gray> <#9CFF8A>Schleichen</#9CFF8A> <gray>absteigen"));
        return true;
    }

    private void steer(Player rider, Wolf wolf, int tick) {
        DogData d = new DogData(wolf);
        Input in = rider.getCurrentInput();
        float yaw = rider.getYaw();
        double rad = Math.toRadians(yaw);
        Vector forward = new Vector(-Math.sin(rad), 0, Math.cos(rad));
        Vector left = new Vector(Math.cos(rad), 0, Math.sin(rad));

        double f = in.isForward() ? 1 : in.isBackward() ? -0.45 : 0;
        double s = in.isLeft() ? 0.7 : in.isRight() ? -0.7 : 0;
        Vector move = forward.multiply(f).add(left.multiply(s));
        Vector vel = wolf.getVelocity();

        double speed = 0.34 * d.breed().speed() * (1 + 0.05 * d.level(Skill.BEI_FUSS));
        boolean sprint = in.isSprint() && f > 0;
        if (sprint) speed *= 1.55;
        if (d.energy() <= 0) speed *= 0.5;
        boolean water = wolf.isInWater() || wolf.isInLava();
        if (water) speed *= 0.72; // schwimmt etwas langsamer

        if (move.lengthSquared() > 0.0001) {
            move.normalize().multiply(speed);
            vel.setX(move.getX());
            vel.setZ(move.getZ());
        } else {
            vel.setX(vel.getX() * 0.55);
            vel.setZ(vel.getZ() * 0.55);
        }
        if (water) {
            swim(wolf, vel, in, move.lengthSquared() > 0.0001, tick);
        } else if (in.isJump() && wolf.isOnGround()) {
            vel.setY(0.78);
            wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 0.6f, 0.7f);
        }
        wolf.setVelocity(vel);
        wolf.setRotation(yaw, 0);

        if (sprint && tick % 3 == 0 && wolf.isOnGround()) {
            wolf.getWorld().spawnParticle(Particle.CLOUD, wolf.getLocation().add(0, 0.1, 0), 3, wolf.getWidth() / 3, 0.05, wolf.getWidth() / 3, 0.01);
        }
        // Reiten ist anstrengend: Sprinten kostet etwas Energie, normales Laufen trainiert Bei Fuß
        if (tick % 200 == 0 && move.lengthSquared() > 0) {
            if (sprint) d.energy(d.energy() - 1);
            plugin.dogs().addXp(wolf, Skill.BEI_FUSS, 1, true);
        }
    }

    /**
     * Schwimmen: Der Hund treibt so, dass Kopf und Reiter über Wasser bleiben.
     * Leertaste = kräftiger Schub nach oben (z. B. um ans Ufer zu klettern).
     */
    private void swim(Wolf wolf, Vector vel, Input in, boolean moving, int tick) {
        double h = wolf.getHeight();
        Location probe = wolf.getLocation();
        // Wie tief steckt der Hund im Wasser? Ziel: Wasserlinie bei ~55 % der Körperhöhe
        boolean deep = isLiquid(probe.clone().add(0, h * 0.55, 0));
        boolean shallow = isLiquid(probe.clone().add(0, h * 0.35, 0));
        double vy = vel.getY();
        if (in.isJump()) {
            // Ufer erklimmen: wenn vorne fester Boden ist, ordentlich Schwung
            boolean shore = false;
            Vector dir = vel.clone().setY(0);
            if (moving && dir.lengthSquared() > 1e-4) {
                Location ahead = probe.clone().add(dir.normalize().multiply(wolf.getWidth() / 2 + 0.6));
                shore = !ahead.getBlock().isPassable() && ahead.clone().add(0, 1, 0).getBlock().isPassable();
            }
            vy = shore ? 0.55 : Math.max(vy, 0.22);
        } else if (deep) {
            vy = Math.min(vy + 0.09, 0.16);     // auftreiben
        } else if (shallow) {
            vy = Math.max(-0.02, vy * 0.5);     // an der Oberfläche halten
        } else {
            vy = Math.min(vy, 0) * 0.6;         // kaum im Wasser: sanft absinken lassen
        }
        vel.setY(vy);
        wolf.setFallDistance(0);
        if (moving && tick % 4 == 0) {
            Location c = probe.clone().add(0, h * 0.55, 0);
            wolf.getWorld().spawnParticle(Particle.SPLASH, c, 6, wolf.getWidth() / 2, 0.05, wolf.getWidth() / 2, 0.05);
            if (tick % 16 == 0) wolf.getWorld().playSound(c, Sound.ENTITY_PLAYER_SWIM, 0.35f, 0.7f);
        }
    }

    private static boolean isLiquid(Location l) {
        org.bukkit.block.Block b = l.getBlock();
        if (b.getType() == org.bukkit.Material.WATER || b.getType() == org.bukkit.Material.LAVA
                || b.getType() == org.bukkit.Material.BUBBLE_COLUMN) return true;
        return b.getBlockData() instanceof org.bukkit.block.data.Waterlogged w && w.isWaterlogged();
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (event.getDismounted() instanceof Wolf w && DogData.isDog(w)) {
            protectLanding(event.getEntity());
            w.setAware(true);
            w.setVelocity(new Vector(0, w.getVelocity().getY(), 0));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        safeLanding.remove(event.getPlayer().getUniqueId());
        if (event.getPlayer().getVehicle() instanceof Wolf w && DogData.isDog(w)) {
            w.removePassenger(event.getPlayer());
            w.setAware(true);
        }
    }

    private void protectLanding(Entity e) {
        if (!(e instanceof Player p)) return;
        p.setFallDistance(0);
        safeLanding.put(p.getUniqueId(), System.currentTimeMillis() + 15_000L);
    }

    /** Kein Fallschaden für den Reithund, seinen Reiter und frisch abgestiegene Reiter. */
    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        if (event.getEntity() instanceof Wolf w && DogData.isDog(w) && new DogData(w).ride()) {
            event.setCancelled(true);
        } else if (event.getEntity() instanceof Player p) {
            if (p.getVehicle() instanceof Wolf w && DogData.isDog(w) && new DogData(w).ride()) event.setCancelled(true);
            else if (safeLanding.remove(p.getUniqueId()) != null) event.setCancelled(true);
        }
    }

    /** Nach Neustart/Chunk-Laden: unbesetzte Hunde wieder "wach" machen. */
    public void onLoad(Wolf wolf) {
        if (wolf.getPassengers().isEmpty()) wolf.setAware(true);
    }
}
