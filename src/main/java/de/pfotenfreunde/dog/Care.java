package de.pfotenfreunde.dog;

import de.pfotenfreunde.Config;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Pflege: streicheln, füttern, bürsten, Kunststücke, beruhigen. */
public final class Care {

    private static final Map<String, Long> COOLDOWNS = new HashMap<>();
    /** Hund → (Spieler → beruhigt bis). Solange greift der Hund diesen Spieler nicht von sich aus an. */
    private static final Map<UUID, Map<UUID, Long>> CALMED = new HashMap<>();

    private Care() {
    }

    private static boolean cooldown(DogEntity dog, String what, long ms) {
        String key = dog.getUUID() + ":" + what;
        long now = System.currentTimeMillis();
        Long until = COOLDOWNS.get(key);
        if (until != null && until > now) return true;
        COOLDOWNS.put(key, now + ms);
        return false;
    }

    public static void pet(ServerPlayer player, DogEntity dog) {
        DogData d = dog.data();
        if (cooldown(dog, "pet", 20_000)) {
            Ui.bar(player, "<gray>" + Ui.esc(d.name()) + " genießt noch die letzten Streicheleinheiten.");
            Fx.particle(dog, ParticleTypes.HEART, Fx.top(dog), 1, 0.2, 0);
            return;
        }
        d.mood(d.mood() + 4);
        d.bond(d.bond() + 1);
        dog.setIsInterested(true);
        Fx.later(30, () -> dog.setIsInterested(false));
        Fx.particle(dog, ParticleTypes.HEART, Fx.top(dog), 5, 0.35, 0);
        Fx.sound(dog, SoundEvents.WOLF_PANT, 1f, 1.2f);
        Ui.bar(player, "<#FF9DE2>❤ <white>" + Ui.esc(d.name()) + "</white> <gray>wedelt mit dem Schwanz. <dark_gray>(Laune +4, Bindung +1)");
    }

    public static boolean feedTreat(ServerPlayer player, DogEntity dog) {
        DogData d = dog.data();
        if (d.hunger() >= 98) {
            Ui.bar(player, "<gray>" + Ui.esc(d.name()) + " ist pappsatt.");
            return false;
        }
        if (!PfotenItems.takeTreat(player)) {
            Ui.send(player, "Du hast keine <#E8A55C>Hundeleckerli</#E8A55C>. <dark_gray>(Weizen + Knochenmehl + Fleisch)");
            return false;
        }
        d.hunger(d.hunger() + 12);
        d.mood(d.mood() + 3);
        if (!cooldown(dog, "treat-bond", 60_000)) d.bond(d.bond() + 1);
        if (dog.getHealth() < dog.getMaxHealth()) dog.heal(2);
        Fx.particle(dog, ParticleTypes.HEART, Fx.top(dog), 2, 0.3, 0);
        Fx.particle(dog, new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.COOKIE)), Fx.top(dog), 6, 0.15, 0.03);
        Fx.sound(dog, SoundEvents.GENERIC_EAT, 0.8f, 1.3f);
        Ui.bar(player, "<#E8A55C>Mampf! <gray>Hunger " + Ui.bar(d.hunger(), 100, 10, Ui.statColor(d.hunger())));
        return true;
    }

    /** Normales Fleisch aus der Hand (Vanilla heilt zusätzlich). */
    public static void feedMeat(DogEntity dog, int nutrition) {
        DogData d = dog.data();
        d.hunger(d.hunger() + nutrition * 3);
        d.mood(d.mood() + 1);
    }

    public static void brush(ServerPlayer player, DogEntity dog) {
        DogData d = dog.data();
        if (cooldown(dog, "brush", 15_000)) {
            Ui.bar(player, "<gray>Das Fell von " + Ui.esc(d.name()) + " glänzt schon.");
            return;
        }
        d.mood(d.mood() + 6);
        d.bond(d.bond() + 1);
        double y = dog.getBbHeight() * 0.6;
        Fx.particle(dog, ParticleTypes.WHITE_ASH, y, 30, 0.4, 0.02);
        Fx.particle(dog, ParticleTypes.HAPPY_VILLAGER, y, 6, 0.4, 0);
        Fx.sound(dog, SoundEvents.BRUSH_GENERIC, 1f, 1.2f);
        Fx.sound(dog, SoundEvents.WOLF_PANT, 0.8f, 1.3f);
        Ui.bar(player, "<#C68650>Bürste, bürste … <gray>Laune " + Ui.bar(d.mood(), 100, 10, Ui.statColor(d.mood())));
    }

    public static void trick(ServerPlayer player, DogEntity dog, Tricks.Trick trick) {
        DogData d = dog.data();
        if (d.level(Skill.KUNSTSTUECKE) < trick.level) {
            Ui.send(player, "Dafür braucht " + Ui.esc(d.name()) + " <#FF9DE2>Kunststücke Lv" + trick.level + "</#FF9DE2>.");
            return;
        }
        if (cooldown(dog, "trick", 4_000)) return;
        if (d.energy() < 2) {
            Ui.send(player, Ui.esc(d.name()) + " ist zu müde für Kunststücke.");
            return;
        }
        d.energy(d.energy() - 2);
        d.mood(d.mood() + 3);
        if (!cooldown(dog, "trick-xp", 30_000)) Dogs.addXp(dog, Skill.KUNSTSTUECKE, 3, true);
        player.closeContainer();
        Tricks.perform(dog, player, trick);
        Ui.bar(player, "<#FF9DE2>" + trick.displayName + "! <gray>" + trick.description);
    }

    // ------------------------------------------------------------------ Beruhigen

    public static boolean isAngryAtPlayer(DogEntity dog) {
        if (dog.getTarget() instanceof Player) return true;
        // nur Wut auf Spieler zählt – kämpft der Hund gegen ein Monster, wird ein Leckerli normal gefüttert
        java.util.UUID t = dog.isAngry() ? dog.getPersistentAngerTarget() : null;
        return t != null && dog.level().getPlayerByUUID(t) != null;
    }

    public static boolean mayCalmAsVictim(DogEntity dog, Player player) {
        return Config.OPFER_DARF_BERUHIGEN.get() && dog.getTarget() instanceof Player t && t.getUUID().equals(player.getUUID());
    }

    public static boolean isCalmedTowards(DogEntity dog, Player player) {
        Map<UUID, Long> m = CALMED.get(dog.getUUID());
        if (m == null) return false;
        Long until = m.get(player.getUUID());
        if (until == null) return false;
        if (until < System.currentTimeMillis()) {
            m.remove(player.getUUID());
            return false;
        }
        return true;
    }

    public static void forgetCalm(UUID dog, UUID player) {
        Map<UUID, Long> m = CALMED.get(dog);
        if (m != null) m.remove(player);
    }

    public static void calm(ServerPlayer player, DogEntity dog) {
        DogData d = dog.data();
        if (!PfotenItems.takeTreat(player)) {
            Ui.send(player, "Du brauchst ein <#E8A55C>Hundeleckerli</#E8A55C>, um " + Ui.esc(d.name()) + " zu beruhigen.");
            return;
        }
        LivingEntity target = dog.getTarget();
        Player targetPlayer = target instanceof Player p ? p : null;
        long seconds = Math.max(5, Config.BERUHIGEN_SEK.get());
        if (targetPlayer != null) {
            CALMED.computeIfAbsent(dog.getUUID(), k -> new HashMap<>()).put(targetPlayer.getUUID(), System.currentTimeMillis() + seconds * 1000);
        }
        if (targetPlayer == null && dog.isAngry()) {
            UUID angry = dog.getPersistentAngerTarget();
            if (angry != null) CALMED.computeIfAbsent(dog.getUUID(), k -> new HashMap<>()).put(angry, System.currentTimeMillis() + seconds * 1000);
        }
        dog.setTarget(null);
        dog.stopBeingAngry();
        dog.setLastHurtByMob(null);
        dog.getNavigation().stop();
        d.hunger(d.hunger() + 6);
        d.mood(d.mood() + 2);
        Fx.particle(dog, ParticleTypes.HEART, Fx.top(dog), 4, 0.3, 0);
        Fx.particle(dog, ParticleTypes.HAPPY_VILLAGER, Fx.top(dog), 8, 0.4, 0);
        Fx.sound(dog, SoundEvents.GENERIC_EAT, 0.8f, 1.2f);
        Fx.sound(dog, SoundEvents.WOLF_WHINE, 0.9f, 1.3f);
        String who = targetPlayer == null ? "" : " und lässt <white>" + Ui.esc(targetPlayer.getGameProfile().getName()) + "</white> in Ruhe";
        Ui.bar(player, "<#7CFF7A>" + Ui.esc(d.name()) + " hat sich beruhigt" + who + ".");
        ServerPlayer owner = Dogs.owner(dog);
        if (owner != null && !owner.equals(player)) {
            Ui.send(owner, "<white>" + Ui.esc(player.getGameProfile().getName()) + "</white> hat " + Ui.esc(d.name()) + " mit einem Leckerli beruhigt.");
        }
    }

    public static void forget(UUID dog) {
        COOLDOWNS.keySet().removeIf(k -> k.startsWith(dog.toString()));
        CALMED.remove(dog);
    }
}
