package de.pfotenfreunde.dog;

import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.util.Fx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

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

    public static void perform(DogEntity dog, Entity viewer, Trick trick) {
        if (!dog.isAlive()) return;
        DogBrain.sit(dog, false);
        dog.getNavigation().stop();
        if (viewer != null) face(dog, viewer.position());
        switch (trick) {
            case PFOTE -> paw(dog);
            case ROLLE -> spin(dog, 20, 1, false);
            case SPRUNG -> {
                dog.setDeltaMovement(dog.getDeltaMovement().add(0, 0.62, 0));
                spin(dog, 14, 1, true);
            }
            case TANZ -> dance(dog);
            case SALTO -> {
                dog.setDeltaMovement(dog.getDeltaMovement().add(0, 0.85, 0));
                spin(dog, 18, 2, true);
            }
        }
    }

    public static void face(DogEntity dog, Vec3 target) {
        Vec3 dir = target.subtract(dog.position());
        if (dir.horizontalDistanceSqr() < 0.01) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        setYaw(dog, yaw);
    }

    private static void setYaw(DogEntity dog, float yaw) {
        dog.setYRot(yaw);
        dog.setYBodyRot(yaw);
        dog.setYHeadRot(yaw);
    }

    private static void paw(DogEntity dog) {
        DogBrain.sit(dog, true);
        dog.setIsInterested(true);
        Fx.particle(dog, ParticleTypes.HEART, dog.getBbHeight(), 3, 0.3, 0);
        Fx.sound(dog, SoundEvents.WOLF_WHINE, 1f, 1.3f);
        Fx.later(30, () -> {
            if (!dog.isAlive()) return;
            dog.setIsInterested(false);
            if (dog.data().mode() != DogData.Mode.SITZ) DogBrain.sit(dog, false);
            Fx.sound(dog, SoundEvents.WOLF_AMBIENT, 1f, 1.4f);
        });
    }

    /** Dreht den Hund turns-mal um 360° in ticks Ticks. */
    public static void spin(DogEntity dog, int ticks, int turns, boolean air) {
        final float start = dog.getYRot();
        int[] t = {0};
        Fx.repeat(0, 1, () -> {
            if (!dog.isAlive() || t[0] > ticks) {
                if (dog.isAlive()) {
                    Fx.particle(dog, air ? ParticleTypes.FIREWORK : ParticleTypes.HAPPY_VILLAGER, 0.3, air ? 14 : 6, 0.3, air ? 0.05 : 0);
                    Fx.sound(dog, SoundEvents.WOLF_AMBIENT, 1f, 1.5f);
                }
                return false;
            }
            setYaw(dog, start + 360f * turns * t[0] / ticks);
            if (air && t[0] % 2 == 0) Fx.particle(dog, ParticleTypes.CRIT, 0.4, 2, 0.2, 0.05);
            t[0]++;
            return true;
        });
    }

    private static void dance(DogEntity dog) {
        int[] step = {0};
        Fx.repeat(0, 6, () -> {
            if (!dog.isAlive() || step[0] >= 8) return false;
            double yawRad = Math.toRadians(dog.getYRot());
            Vec3 side = new Vec3(Math.cos(yawRad), 0, Math.sin(yawRad)).scale(step[0] % 2 == 0 ? 0.22 : -0.22);
            if (dog.onGround()) {
                dog.setDeltaMovement(side.x, 0.32, side.z);
                dog.hurtMarked = true;
            }
            Fx.particle(dog, ParticleTypes.NOTE, dog.getBbHeight() + 0.4, 1, 0.2, step[0] / 8.0);
            Fx.sound(dog, SoundEvents.NOTE_BLOCK_BELL, 0.6f, 0.8f + step[0] * 0.1f);
            step[0]++;
            return true;
        });
    }

    /** Kurze Reaktion passend zur trainierten Fähigkeit (für das Trainings-Signal). */
    public static void skillCue(DogEntity dog, Skill skill) {
        switch (skill) {
            case GEHORSAM -> {
                DogBrain.sit(dog, true);
                Fx.sound(dog, SoundEvents.WOLF_AMBIENT, 1f, 1.2f);
            }
            case BEI_FUSS, ROBUSTHEIT -> {
                DogBrain.sit(dog, false);
                hop(dog, skill == Skill.BEI_FUSS ? 0.35 : 0.45);
            }
            case APPORTIEREN -> {
                DogBrain.sit(dog, false);
                dog.setIsInterested(true);
                Fx.later(20, () -> dog.setIsInterested(false));
            }
            case BEWACHEN, KAMPF -> {
                DogBrain.sit(dog, false);
                Fx.sound(dog, SoundEvents.WOLF_GROWL, 0.8f, 1.1f);
                Fx.particle(dog, ParticleTypes.ANGRY_VILLAGER, dog.getBbHeight() + 0.2, 1, 0, 0);
            }
            case SPUERNASE -> {
                dog.setIsInterested(true);
                Fx.particle(dog, ParticleTypes.WAX_OFF, 0.3, 8, 0.3, 0);
                Fx.later(20, () -> dog.setIsInterested(false));
            }
            case KUNSTSTUECKE -> spin(dog, 12, 1, false);
            case ELIXIERE -> {
                DogBrain.sit(dog, true);
                Fx.particle(dog, ParticleTypes.WITCH, dog.getBbHeight(), 14, 0.3, 0.02);
                Fx.sound(dog, SoundEvents.BREWING_STAND_BREW, 0.6f, 1.5f);
            }
            case AURA -> {
                DogBrain.sit(dog, false);
                for (int i = 0; i < 16; i++) {
                    double a = Math.PI * 2 * i / 16;
                    Fx.particle(dog, ParticleTypes.SOUL_FIRE_FLAME, dog.getX() + Math.cos(a) * 1.2, dog.getY() + 0.2,
                            dog.getZ() + Math.sin(a) * 1.2, 1, 0, 0, 0, 0);
                }
                Fx.sound(dog, SoundEvents.SCULK_SHRIEKER_SHRIEK, 0.4f, 1.6f);
            }
        }
    }

    private static void hop(DogEntity dog, double vy) {
        dog.setDeltaMovement(dog.getDeltaMovement().x, vy, dog.getDeltaMovement().z);
        dog.hurtMarked = true;
    }
}
