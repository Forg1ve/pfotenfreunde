package de.pfotenfreunde.dog;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.npc.AbstractVillager;

import java.util.List;
import java.util.Set;

/** Wer ist ein Feind? Und welche Monster verscheucht die Aura auf welcher Stufe? */
public final class Hostility {

    private Hostility() {
    }

    /**
     * Feindliche Monster – auch aus anderen Mods, solange sie als Monster ({@link Enemy}) gelten.
     * Villager, Tiere, Golems, gezähmte Tiere und neutrale Mobs (solange nicht wütend) zählen nicht.
     */
    public static boolean isHostile(Entity e) {
        if (!(e instanceof LivingEntity le) || !le.isAlive()) return false;
        if (e instanceof Hoglin) return true;
        if (e instanceof Animal || e instanceof AbstractGolem || e instanceof AbstractVillager) return false;
        if (e instanceof TamableAnimal t && t.isTame()) return false;
        if (!(e instanceof Enemy)) return false;
        if (e instanceof EnderMan em) return em.getTarget() != null;
        if (e instanceof NeutralMob nm && !(e instanceof EnderMan)) return nm.isAngry() || ((Mob) e).getTarget() != null;
        return true;
    }

    /** Für die Wache: Feinde, aber keine Creeper (die würden neben dir explodieren). */
    public static boolean isGuardTarget(Entity e) {
        return isHostile(e) && !(e instanceof Creeper);
    }

    /** Monsterarten, die die Aura je Stufe verscheucht (kumulativ). Stufe 5 verscheucht zusätzlich alle Mod-Monster. */
    private static final List<Set<String>> AURA_TIERS = List.of(
            Set.of("creeper", "spider", "cave_spider", "silverfish"),
            Set.of("zombie", "husk", "drowned", "zombie_villager", "slime"),
            Set.of("skeleton", "stray", "witch"),
            Set.of("pillager", "vindicator", "evoker", "enderman", "phantom"),
            Set.of("blaze", "magma_cube", "wither_skeleton", "piglin_brute", "hoglin", "zoglin", "ravager"));

    public static boolean scaredBy(Entity e, int auraLevel) {
        if (!(e instanceof Mob)) return false;
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (key == null) return false;
        if (!key.getNamespace().equals("minecraft")) {
            // Monster aus Mods: ab Stufe 5, Bosse nie
            return auraLevel >= 5 && e instanceof Enemy && ((Mob) e).getMaxHealth() <= 60;
        }
        for (int i = 0; i < Math.min(auraLevel, AURA_TIERS.size()); i++) {
            if (AURA_TIERS.get(i).contains(key.getPath())) return true;
        }
        return false;
    }

    public static String tierText(int level) {
        return switch (level) {
            case 1 -> "Creeper, Spinnen, Silberfische";
            case 2 -> "+ Zombies, Ertrunkene, Schleime";
            case 3 -> "+ Skelette, Eiswanderer, Hexen";
            case 4 -> "+ Plünderer, Diener, Endermen, Phantome";
            case 5 -> "+ Lohen, Wither-Skelette, Hoglins, Verwüster, Mod-Monster";
            default -> "noch keine";
        };
    }
}
