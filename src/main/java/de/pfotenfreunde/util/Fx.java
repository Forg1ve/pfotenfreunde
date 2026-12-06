package de.pfotenfreunde.util;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Kleine Helfer für Partikel, Töne und zeitversetzte Aufgaben (Server-Ticks). */
public final class Fx {

    private Fx() {
    }

    public static void sound(Entity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.NEUTRAL, volume, pitch);
    }

    public static void sound(Entity at, Holder<SoundEvent> sound, float volume, float pitch) {
        sound(at, sound.value(), volume, pitch);
    }

    public static void sound(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.NEUTRAL, volume, pitch);
    }

    /** Ton nur für diesen Spieler. */
    public static void ping(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.playNotifySound(sound, SoundSource.PLAYERS, volume, pitch);
    }

    public static void ping(ServerPlayer p, Holder<SoundEvent> sound, float volume, float pitch) {
        ping(p, sound.value(), volume, pitch);
    }

    public static void particle(Entity at, ParticleOptions type, double dy, int count, double spread, double speed) {
        particle(at, type, at.getX(), at.getY() + dy, at.getZ(), count, spread, spread * 0.6, spread, speed);
    }

    public static void particle(Entity at, ParticleOptions type, double x, double y, double z, int count,
                                double dx, double dy, double dz, double speed) {
        if (at.level() instanceof ServerLevel sl) sl.sendParticles(type, x, y, z, count, dx, dy, dz, speed);
    }

    public static void particle(ServerLevel level, ParticleOptions type, Vec3 p, int count, double dx, double dy, double dz, double speed) {
        level.sendParticles(type, p.x, p.y, p.z, count, dx, dy, dz, speed);
    }

    /** Kopfhöhe eines Wesens. */
    public static double top(Entity e) {
        return e.getBbHeight() + 0.15;
    }

    // ------------------------------------------------------------------ Planer

    private record Task(long at, Runnable run) {
    }

    private record Repeat(int every, BooleanSupplier step, long[] next) {
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Repeat> REPEATS = new ArrayList<>();
    private static long tick;

    /** Führt etwas nach {@code delay} Ticks auf dem Server-Thread aus. */
    public static void later(int delay, Runnable run) {
        TASKS.add(new Task(tick + Math.max(1, delay), run));
    }

    /** Wiederholt {@code step} alle {@code every} Ticks, bis es false liefert. */
    public static void repeat(int delay, int every, BooleanSupplier step) {
        REPEATS.add(new Repeat(Math.max(1, every), step, new long[]{tick + Math.max(0, delay)}));
    }

    public static long now() {
        return tick;
    }

    /** Vom Server-Tick aufgerufen. */
    public static void tick() {
        tick++;
        if (!TASKS.isEmpty()) {
            List<Task> due = new ArrayList<>();
            for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
                Task t = it.next();
                if (t.at <= tick) {
                    due.add(t);
                    it.remove();
                }
            }
            for (Task t : due) run(t.run);
        }
        if (!REPEATS.isEmpty()) {
            List<Repeat> copy = new ArrayList<>(REPEATS);
            for (Repeat r : copy) {
                if (r.next[0] > tick) continue;
                r.next[0] = tick + r.every;
                boolean go;
                try {
                    go = r.step.getAsBoolean();
                } catch (RuntimeException e) {
                    go = false;
                    org.slf4j.LoggerFactory.getLogger("pfotenfreunde").warn("Aufgabe fehlgeschlagen", e);
                }
                if (!go) REPEATS.remove(r);
            }
        }
    }

    private static void run(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("pfotenfreunde").warn("Aufgabe fehlgeschlagen", e);
        }
    }

    public static void clear() {
        TASKS.clear();
        REPEATS.clear();
    }
}
