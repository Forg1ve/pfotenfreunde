package de.pfotenfreunde.dog;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

/** Kleine Animationen, die ein Hund vorführen kann (Kunststücke und Trainings-Reaktionen). */
public final class Tricks {

    public enum Trick {
        PFOTE("Pfote geben", 1, "Er reicht dir höflich die Pfote."),
        ROLLE("Rolle", 2, "Einmal im Kreis drehen!"),
        SPRUNG("Sprung", 3, "Ein Luftsprung mit Drehung."),
        TANZ("Tanz", 4, "Hüpft fröhlich hin und her."),
        SALTO("Salto", 5, "Der große Showabschluss.");

        public final String displayName;
        public final int level;
        public final String description;

        Trick(String displayName, int level, String description) {
            this.displayName = displayName;
            this.level = level;
            this.description = description;
        }
    }

    private Tricks() {
    }

    public static void perform(Plugin plugin, Wolf wolf, Player viewer, Trick trick) {
        if (!wolf.isValid()) return;
        wolf.setSitting(false);
        wolf.getPathfinder().stopPathfinding();
        if (viewer != null) face(wolf, viewer.getLocation());
        switch (trick) {
            case PFOTE -> paw(plugin, wolf);
            case ROLLE -> spin(plugin, wolf, 20, 1, false);
            case SPRUNG -> {
                wolf.setVelocity(new Vector(0, 0.62, 0));
                spin(plugin, wolf, 14, 1, true);
            }
            case TANZ -> dance(plugin, wolf);
            case SALTO -> {
                wolf.setVelocity(new Vector(0, 0.85, 0));
                spin(plugin, wolf, 18, 2, true);
            }
        }
    }

    public static void face(Wolf wolf, Location target) {
        Vector dir = target.toVector().subtract(wolf.getLocation().toVector());
        if (dir.lengthSquared() < 0.01) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
        wolf.setRotation(yaw, 0);
    }

    private static void paw(Plugin plugin, Wolf wolf) {
        wolf.setSitting(true);
        wolf.setInterested(true);
        Location l = wolf.getLocation().add(0, wolf.getHeight(), 0);
        wolf.getWorld().spawnParticle(Particle.HEART, l, 3, 0.3, 0.2, 0.3, 0);
        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_WHINE, 1f, 1.3f);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!wolf.isValid()) return;
            wolf.setInterested(false);
            wolf.setSitting(false);
            wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.4f);
        }, 30L);
    }

    /** Dreht den Hund turns-mal um 360° in ticks Ticks. */
    public static void spin(Plugin plugin, Wolf wolf, int ticks, int turns, boolean air) {
        final float start = wolf.getYaw();
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!wolf.isValid() || t > ticks) {
                    if (wolf.isValid()) {
                        Location l = wolf.getLocation().add(0, 0.3, 0);
                        wolf.getWorld().spawnParticle(air ? Particle.FIREWORK : Particle.HAPPY_VILLAGER, l, air ? 14 : 6, 0.3, 0.2, 0.3, air ? 0.05 : 0);
                        wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.5f);
                    }
                    cancel();
                    return;
                }
                float yaw = start + 360f * turns * t / ticks;
                wolf.setRotation(yaw, 0);
                if (air && t % 2 == 0) wolf.getWorld().spawnParticle(Particle.CRIT, wolf.getLocation().add(0, 0.4, 0), 2, 0.2, 0.2, 0.2, 0.05);
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static void dance(Plugin plugin, Wolf wolf) {
        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (!wolf.isValid() || step >= 8) {
                    cancel();
                    return;
                }
                double yawRad = Math.toRadians(wolf.getYaw());
                Vector side = new Vector(Math.cos(yawRad), 0, Math.sin(yawRad)).multiply(step % 2 == 0 ? 0.22 : -0.22);
                if (wolf.isOnGround()) wolf.setVelocity(side.setY(0.32));
                wolf.getWorld().spawnParticle(Particle.NOTE, wolf.getLocation().add(0, wolf.getHeight() + 0.4, 0), 1, 0.2, 0, 0.2, step / 8.0);
                wolf.getWorld().playSound(wolf.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.6f, 0.8f + step * 0.1f);
                step++;
            }
        }.runTaskTimer(plugin, 0L, 6L);
    }

    /** Kurze Reaktion passend zur trainierten Fähigkeit (für das Trainings-Signal). */
    public static void skillCue(Plugin plugin, Wolf wolf, de.pfotenfreunde.breed.Skill skill, Player trainer) {
        switch (skill) {
            case GEHORSAM -> {
                wolf.setSitting(true);
                wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.2f);
            }
            case BEI_FUSS -> {
                wolf.setSitting(false);
                wolf.setVelocity(new Vector(0, 0.35, 0));
            }
            case APPORTIEREN -> {
                wolf.setSitting(false);
                wolf.setInterested(true);
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> wolf.setInterested(false), 20L);
            }
            case BEWACHEN, KAMPF -> {
                wolf.setSitting(false);
                wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_GROWL, 0.8f, 1.1f);
                wolf.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, wolf.getLocation().add(0, wolf.getHeight() + 0.2, 0), 1);
            }
            case SPUERNASE -> {
                wolf.setInterested(true);
                wolf.getWorld().spawnParticle(Particle.WAX_OFF, wolf.getLocation().add(0, 0.3, 0), 8, 0.3, 0.1, 0.3, 0);
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> wolf.setInterested(false), 20L);
            }
            case KUNSTSTUECKE -> spin(plugin, wolf, 12, 1, false);
            case ROBUSTHEIT -> {
                wolf.setSitting(false);
                wolf.setVelocity(new Vector(0, 0.45, 0));
            }
            case ELIXIERE -> {
                wolf.setSitting(true);
                wolf.getWorld().spawnParticle(Particle.WITCH, wolf.getLocation().add(0, wolf.getHeight(), 0), 14, 0.3, 0.3, 0.3, 0.02);
                wolf.getWorld().playSound(wolf.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.6f, 1.5f);
            }
            case AURA -> {
                wolf.setSitting(false);
                for (int i = 0; i < 16; i++) {
                    double a = Math.PI * 2 * i / 16;
                    wolf.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, wolf.getLocation().add(Math.cos(a) * 1.2, 0.2, Math.sin(a) * 1.2), 1, 0, 0, 0, 0);
                }
                wolf.getWorld().playSound(wolf.getLocation(), Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 0.4f, 1.6f);
            }
        }
    }
}
