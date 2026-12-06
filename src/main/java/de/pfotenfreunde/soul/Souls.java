package de.pfotenfreunde.soul;

import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.dog.DogBrain;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import de.pfotenfreunde.dog.Dogs;
import de.pfotenfreunde.item.PfotenItems;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * Stirbt ein Hund, landet seine Seele im Inventar des Besitzers. Die Seele enthält alle Daten des Hundes.
 * Aus Seele + 2 Goldenen Äpfeln + Ghast-Träne + Knochenblock entsteht ein Erweckungsritual,
 * das den Hund mit allen Fähigkeiten, Training und Bindung zurückholt.
 */
public final class Souls {

    public static final String TAG = "PfotenSeele";

    private Souls() {
    }

    // ------------------------------------------------------------------ Seele erzeugen

    public static void onDeath(DogEntity dog) {
        UUID ownerId = dog.getOwnerUUID();
        if (ownerId == null) return;
        ItemStack soul = createSoul(dog);
        ServerPlayer owner = Dogs.owner(dog);
        if (owner != null) give(owner, soul);
        else storePending(ownerId, soul);
    }

    private static ItemStack createSoul(DogEntity dog) {
        DogData d = dog.data();
        CompoundTag s = new CompoundTag();
        s.put("data", dog.pfoten().copy());
        s.putUUID("owner", dog.getOwnerUUID());
        s.putString("name", d.name());
        s.putString("breed", dog.breed().id());
        s.putInt("level", d.totalLevel());
        s.putInt("collar", dog.getCollarColor().getId());
        s.putBoolean("baby", dog.isBaby());
        ItemStack it = soulItem(d.name(), dog.breed(), d.totalLevel());
        it.getOrCreateTag().put(TAG, s);
        return it;
    }

    private static ItemStack soulItem(String name, Breed breed, int level) {
        ItemStack it = Ui.item(PfotenItems.SEELE.get(), "<#9FE8FF><b>Seele von " + Ui.esc(name), List.of(
                "<gray>" + breed.name() + " <dark_gray>·</dark_gray> <#FFD36B>Lv " + level,
                "<gray>Alle Fähigkeiten, das Training und die",
                "<gray>Bindung sind in dieser Seele bewahrt.",
                "",
                "<#9FE8FF>Erweckungsritual herstellen:",
                "<gray>       <white>Ghast-Träne",
                "<gray>Goldener Apfel · <#9FE8FF>Seele</#9FE8FF> · Goldener Apfel",
                "<gray>       <white>Knochenblock"));
        return Ui.glow(it);
    }

    private static void give(ServerPlayer owner, ItemStack soul) {
        if (!owner.getInventory().add(soul)) {
            owner.drop(soul, false);
            Ui.send(owner, "Dein Inventar ist voll – die Seele liegt zu deinen Füßen.");
        }
        Fx.ping(owner, SoundEvents.SOUL_ESCAPE, 1f, 0.8f);
        Ui.send(owner, "<#9FE8FF>Die Seele deines Hundes ist bei dir.</#9FE8FF> Mit einem <white>Erweckungsritual</white> kannst du ihn zurückholen.");
    }

    private static void storePending(UUID owner, ItemStack soul) {
        PfotenData data = PfotenData.get();
        CompoundTag sec = data.section("seelen");
        ListTag list = sec.getList(owner.toString(), Tag.TAG_COMPOUND);
        list.add(soul.save(new CompoundTag()));
        sec.put(owner.toString(), list);
        data.setDirty();
    }

    /** Beim Joinen: Seelen von Hunden, die starben, während der Besitzer offline war. */
    public static void giveOnJoin(ServerPlayer p) {
        PfotenData data = PfotenData.get();
        CompoundTag sec = data.section("seelen");
        String key = p.getUUID().toString();
        if (!sec.contains(key)) return;
        ListTag list = sec.getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack it = ItemStack.of(list.getCompound(i));
            if (!it.isEmpty()) give(p, it);
        }
        sec.remove(key);
        data.setDirty();
    }

    public static boolean isSoul(ItemStack stack) {
        return stack.is(PfotenItems.SEELE.get()) && stack.hasTag() && stack.getTag().contains(TAG);
    }

    public static boolean isRitual(ItemStack stack) {
        return stack.is(PfotenItems.RITUAL.get()) && stack.hasTag() && stack.getTag().contains(TAG);
    }

    /** Ergebnis des Rezepts: Ritual mit den Daten der Seele. */
    public static ItemStack ritualFrom(ItemStack soul) {
        CompoundTag s = soul.getTag().getCompound(TAG).copy();
        String name = s.getString("name");
        ItemStack ritual = Ui.item(PfotenItems.RITUAL.get(), "<#9FE8FF><b>Erweckungsritual: " + Ui.esc(name), List.of(
                "<gray>Rechtsklick auf den Boden startet das Ritual.",
                "<gray>" + Ui.esc(name) + " kehrt mit allen Fähigkeiten,",
                "<gray>dem Training und der Bindung zurück.",
                "",
                "<dark_gray>Nur der Besitzer kann das Ritual durchführen."));
        Ui.glow(ritual);
        ritual.getOrCreateTag().put(TAG, s);
        return ritual;
    }

    // ------------------------------------------------------------------ Ritual

    /** @return true, wenn das Item benutzt wurde */
    public static boolean use(ServerPlayer player, ItemStack item, Vec3 at) {
        if (isSoul(item)) {
            Ui.send(player, "Stelle aus der Seele ein <#9FE8FF>Erweckungsritual</#9FE8FF> her (Werkbank: Ghast-Träne oben, "
                    + "Goldene Äpfel links und rechts, Knochenblock unten).");
            return true;
        }
        if (!isRitual(item)) return false;
        CompoundTag s = item.getTag().getCompound(TAG).copy();
        if (s.hasUUID("owner") && !s.getUUID("owner").equals(player.getUUID())) {
            ServerPlayer real = player.server.getPlayerList().getPlayer(s.getUUID("owner"));
            String who = real != null ? real.getGameProfile().getName()
                    : player.server.getProfileCache() == null ? null
                    : player.server.getProfileCache().get(s.getUUID("owner")).map(com.mojang.authlib.GameProfile::getName).orElse(null);
            Ui.send(player, "Diese Seele gehört <white>" + Ui.esc(who == null ? "jemand anderem" : who)
                    + "</white>. Nur der Besitzer kann das Ritual durchführen.");
            return true;
        }
        if (!s.contains("data")) {
            Ui.send(player, "Dieses Ritual ist leer.");
            return true;
        }
        if (!player.getAbilities().instabuild) item.shrink(1);
        ritual(player, at, s);
        return true;
    }

    private static void ritual(ServerPlayer player, Vec3 loc, CompoundTag s) {
        String name = s.getString("name");
        ServerLevel level = player.serverLevel();
        Ui.title(player, "<#9FE8FF><b>Erweckungsritual", "<gray>" + Ui.esc(name) + " kehrt zurück …", 6, 70, 12);
        Fx.sound(level, loc, SoundEvents.BEACON_ACTIVATE, 1f, 0.7f);
        int[] t = {0};
        Fx.repeat(0, 1, () -> {
            if (t[0] >= 100) {
                revive(player, level, loc, s);
                return false;
            }
            double progress = t[0] / 100.0;
            for (int i = 0; i < 3; i++) {
                double a = t[0] * 0.35 + i * Math.PI * 2 / 3;
                double r = 1.6 * (1 - progress) + 0.3;
                Vec3 p = loc.add(Math.cos(a) * r, 0.1 + progress * 1.6, Math.sin(a) * r);
                level.sendParticles(ParticleTypes.SOUL, p.x, p.y, p.z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
            if (t[0] % 20 == 0) Fx.sound(level, loc, SoundEvents.SOUL_ESCAPE, 1f, 0.6f + (float) progress);
            if (t[0] % 4 == 0) level.sendParticles(ParticleTypes.SCULK_SOUL, loc.x, loc.y + 0.2, loc.z, 2, 0.6, 0.1, 0.6, 0.01);
            t[0]++;
            return true;
        });
    }

    private static void revive(ServerPlayer player, ServerLevel level, Vec3 loc, CompoundTag s) {
        String name = s.getString("name");
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(loc);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        DogEntity dog = Pfotenfreunde.DOG.get().create(level);
        if (dog == null) return;
        dog.moveTo(loc.x, loc.y, loc.z, player.getYRot() + 180, 0);
        dog.loadPfoten(s.getCompound("data"));
        dog.setTame(true);
        dog.setOwnerUUID(player.getUUID());
        dog.setPersistenceRequired();
        dog.setCollarColor(DyeColor.byId(s.getInt("collar")));
        if (s.getBoolean("baby")) dog.setAge(-24000);
        DogData d = dog.data();
        d.mode(DogData.Mode.FOLGEN);
        d.ride(false);
        d.armor(d.maxArmor());
        d.hunger(Math.max(d.hunger(), 60));
        d.energy(Math.max(d.energy(), 60));
        dog.applyAttributes();
        dog.setHealth(dog.getMaxHealth());
        dog.updateName();
        level.addFreshEntity(dog);
        PfotenData.get().update(dog);
        DogBrain.applyEffects(dog, d);
        Fx.particle(dog, ParticleTypes.TOTEM_OF_UNDYING, 0.6, 60, 0.4, 0.35);
        Fx.particle(dog, ParticleTypes.HEART, dog.getBbHeight() + 0.2, 8, 0.4, 0);
        Fx.sound(dog, SoundEvents.TOTEM_USE, 0.8f, 1.2f);
        Fx.sound(dog, SoundEvents.WOLF_AMBIENT, 1f, 1.2f);
        if (!player.hasDisconnected()) {
            Ui.send(player, "<#9FE8FF>" + Ui.esc(name) + " ist zurück!</#9FE8FF> Alle Fähigkeiten, das Training und die Bindung sind wie zuvor.");
        }
    }
}
