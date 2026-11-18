package de.pfotenfreunde.dog;

import org.bukkit.entity.Animals;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Golem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Tameable;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Wer ist ein Feind? Und welche Monster verscheucht die Aura auf welcher Stufe? */
public final class Hostility {

    private Hostility() {
    }

    /** Feindliche Monster. Villager, Tiere, Golems und neutrale Mobs (solange nicht wütend) zählen nicht. */
    public static boolean isHostile(Entity e) {
        if (!(e instanceof LivingEntity le) || le.isDead()) return false;
        if (e instanceof org.bukkit.entity.Hoglin) return true;
        if (e instanceof Animals || e instanceof Golem || e instanceof org.bukkit.entity.AbstractVillager) return false;
        if (e instanceof Tameable t && t.isTamed()) return false;
        if (!(e instanceof Enemy)) return false;
        if (e instanceof PigZombie pz) return pz.isAngry();
        if (e instanceof Enderman em) return em.getTarget() != null;
        return true;
    }

    /** Für die Wache: Feinde, aber keine Creeper (die würden neben dir explodieren). */
    public static boolean isGuardTarget(Entity e) {
        return isHostile(e) && !(e instanceof Creeper);
    }

    /** Monsterarten, die die Aura je Stufe verscheucht (kumulativ). */
    private static final List<Set<EntityType>> AURA_TIERS = List.of(
            EnumSet.of(EntityType.CREEPER, EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.SILVERFISH),
            EnumSet.of(EntityType.ZOMBIE, EntityType.HUSK, EntityType.DROWNED, EntityType.ZOMBIE_VILLAGER, EntityType.SLIME),
            EnumSet.of(EntityType.SKELETON, EntityType.STRAY, EntityType.BOGGED, EntityType.WITCH),
            EnumSet.of(EntityType.PILLAGER, EntityType.VINDICATOR, EntityType.EVOKER, EntityType.ENDERMAN, EntityType.PHANTOM),
            EnumSet.of(EntityType.BLAZE, EntityType.MAGMA_CUBE, EntityType.WITHER_SKELETON, EntityType.PIGLIN_BRUTE,
                    EntityType.HOGLIN, EntityType.ZOGLIN, EntityType.RAVAGER, EntityType.BREEZE));

    public static boolean scaredBy(Entity e, int auraLevel) {
        if (!(e instanceof Mob)) return false;
        for (int i = 0; i < Math.min(auraLevel, AURA_TIERS.size()); i++) {
            if (AURA_TIERS.get(i).contains(e.getType())) return true;
        }
        return false;
    }

    public static String tierText(int level) {
        return switch (level) {
            case 1 -> "Creeper, Spinnen, Silberfische";
            case 2 -> "+ Zombies, Ertrunkene, Schleime";
            case 3 -> "+ Skelette, Eiswanderer, Hexen";
            case 4 -> "+ Plünderer, Diener, Endermen, Phantome";
            case 5 -> "+ Lohen, Wither-Skelette, Hoglins, Verwüster";
            default -> "noch keine";
        };
    }
}
