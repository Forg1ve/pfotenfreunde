package de.pfotenfreunde.dog;

import de.pfotenfreunde.Config;
import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.data.PfotenData;
import de.pfotenfreunde.train.Training;
import de.pfotenfreunde.util.Fx;
import de.pfotenfreunde.util.Ui;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Zentrale Logik rund um Hunde: erschaffen, Erfahrung, suchen, rufen, bezahlen. */
public final class Dogs {

    private static final DyeColor[] COLLARS = {DyeColor.RED, DyeColor.BLUE, DyeColor.LIME, DyeColor.ORANGE,
            DyeColor.PURPLE, DyeColor.PINK, DyeColor.CYAN, DyeColor.YELLOW};

    private Dogs() {
    }

    public static MinecraftServer server() {
        return ServerLifecycleHooks.getCurrentServer();
    }

    // ------------------------------------------------------------------ Erschaffen

    /** Setzt die Startwerte eines frisch entstandenen Hundes. */
    public static void initNew(DogEntity dog, Breed breed) {
        dog.setBreed(breed);
        DogData d = dog.data();
        if (!dog.pfoten().contains("name")) d.name(breed.name());
        d.hunger(85);
        d.mood(80);
        d.energy(100);
        d.bond(15);
        d.mode(DogData.Mode.FOLGEN);
        d.born(System.currentTimeMillis());
        dog.setCollarColor(COLLARS[ThreadLocalRandom.current().nextInt(COLLARS.length)]);
        dog.setPersistenceRequired();
        dog.applyAttributes();
        dog.setHealth(dog.getMaxHealth());
        dog.updateName();
    }

    /** Erschafft einen neuen Hund neben dem Spieler. */
    public static DogEntity spawn(ServerPlayer owner, Breed breed, String name, boolean baby, Vec3 at) {
        ServerLevel level = owner.serverLevel();
        DogEntity dog = Pfotenfreunde.DOG.get().create(level);
        if (dog == null) return null;
        dog.moveTo(at.x, at.y, at.z, owner.getYRot() + 180, 0);
        dog.setBreed(breed);
        dog.setTame(true);
        dog.setOwnerUUID(owner.getUUID());
        dog.data().name(name == null || name.isBlank() ? breed.name() : name);
        initNew(dog, breed);
        if (baby) dog.setAge(-24000);
        level.addFreshEntity(dog);
        dog.updateName();
        PfotenData.get().update(dog);
        return dog;
    }

    /** Macht aus einem (gerade gezähmten) normalen Wolf einen Rassehund. Der Wolf wird ersetzt. */
    public static DogEntity convert(ServerPlayer owner, Wolf wolf, Breed breed) {
        if (wolf instanceof DogEntity || !(wolf.level() instanceof ServerLevel level)) return null;
        DogEntity dog = Pfotenfreunde.DOG.get().create(level);
        if (dog == null) return null;
        dog.moveTo(wolf.getX(), wolf.getY(), wolf.getZ(), wolf.getYRot(), wolf.getXRot());
        dog.setBreed(breed);
        dog.setTame(true);
        dog.setOwnerUUID(owner.getUUID());
        dog.data().name(breed.name());
        initNew(dog, breed);
        dog.setCollarColor(wolf.getCollarColor());
        dog.setAge(wolf.getAge());
        if (wolf.hasCustomName()) dog.data().name(wolf.getCustomName().getString());
        dog.updateName();
        wolf.discard();
        level.addFreshEntity(dog);
        Fx.particle(dog, ParticleTypes.HAPPY_VILLAGER, 0.6, 16, 0.5, 0);
        PfotenData.get().update(dog);
        return dog;
    }

    public static Breed randomBreed() {
        List<Breed> pool = new ArrayList<>();
        for (Breed b : Breeds.all()) {
            int w = switch (b.tier()) {
                case GEWOEHNLICH -> 4;
                case SELTEN -> 2;
                case EPISCH -> 1;
            };
            if (b.id().equals("mischling")) w = 8;
            for (int i = 0; i < w; i++) pool.add(b);
        }
        return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    // ------------------------------------------------------------------ Erfahrung

    /** @return tatsächlich vergebene XP (Talent, Bindung und Gehorsam-Grenze berücksichtigt) */
    public static int addXp(DogEntity dog, Skill skill, double baseAmount, boolean applyTalent) {
        DogData d = dog.data();
        int before = d.level(skill);
        int capXp = Skill.xpForLevel(d.cap(skill));
        int current = d.xp(skill);
        if (current >= capXp) return 0;
        double amount = baseAmount;
        if (applyTalent) amount *= dog.breed().talentMultiplier(skill);
        amount *= 1 + d.bond() / 250.0;
        int gained = (int) Math.max(1, Math.round(amount));
        gained = Math.min(gained, capXp - current);
        d.xp(skill, current + gained);
        int after = d.level(skill);
        if (after > before) onLevelUp(dog, skill, after);
        return gained;
    }

    private static void onLevelUp(DogEntity dog, Skill skill, int level) {
        DogData d = dog.data();
        dog.applyAttributes();
        dog.updateName();
        PfotenData.get().update(dog);
        Fx.particle(dog, ParticleTypes.TOTEM_OF_UNDYING, dog.getBbHeight() + 0.3, 40, 0.4, 0.25);
        Fx.particle(dog, ParticleTypes.HEART, dog.getBbHeight() + 0.3, 6, 0.4, 0);
        ServerPlayer owner = owner(dog);
        if (owner != null) {
            Fx.ping(owner, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
            Ui.title(owner, "<" + skill.color + "><b>" + skill.displayName + " " + roman(level) + "</b>",
                    "<gray>" + Ui.esc(d.name()) + " ist besser geworden!", 4, 44, 10);
            Ui.send(owner, "<white>" + Ui.esc(d.name()) + "</white> hat <" + skill.color + ">" + skill.displayName
                    + " Stufe " + level + "</" + skill.color + "> erreicht!" + levelHint(skill, level));
        }
    }

    private static String levelHint(Skill skill, int level) {
        return switch (skill) {
            case GEHORSAM -> level == 1 ? " <dark_gray>(Bleib/Wache und Reiten freigeschaltet)" : level == 2 ? " <dark_gray>(Pfeife ruft jetzt überall)" : "";
            case KUNSTSTUECKE -> " <dark_gray>(neues Kunststück: " + Tricks.Trick.values()[Math.min(level, 5) - 1].displayName + ")";
            case SPUERNASE -> level == 3 ? " <dark_gray>(wittert jetzt Erze)" : level == 5 ? " <dark_gray>(wittert Diamanten!)" : "";
            case APPORTIEREN -> level == 1 ? " <dark_gray>(sammelt jetzt Beute ein)" : "";
            case AURA -> level == 1 ? " <dark_gray>(Aura-Modus freigeschaltet)" : " <dark_gray>(vertreibt jetzt: " + Hostility.tierText(level) + ")";
            case ELIXIERE -> level == 2 || level == 4 || level == 5 ? " <dark_gray>(neuer Effekt-Platz, sobald die Gesamtstufe reicht)" : "";
            case ROBUSTHEIT -> " <dark_gray>(Rüstung jetzt " + DogData.maxArmor(level) + ")";
            case BEI_FUSS -> level == 1 ? " <dark_gray>(Bei-Fuß-Modus freigeschaltet)" : "";
            default -> "";
        };
    }

    public static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    // ------------------------------------------------------------------ Suchen

    public static ServerPlayer owner(DogEntity dog) {
        UUID id = dog.getOwnerUUID();
        MinecraftServer s = server();
        return id == null || s == null ? null : s.getPlayerList().getPlayer(id);
    }

    public static boolean isOwner(DogEntity dog, Player player) {
        return player.getUUID().equals(dog.getOwnerUUID());
    }

    public static DogEntity loaded(UUID id) {
        MinecraftServer s = server();
        if (s == null || id == null) return null;
        for (ServerLevel level : s.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e instanceof DogEntity dog && dog.isAlive()) return dog;
        }
        return null;
    }

    public static List<DogEntity> loadedDogs(UUID owner) {
        List<DogEntity> list = new ArrayList<>();
        for (PfotenData.Entry e : PfotenData.get().of(owner)) {
            DogEntity dog = loaded(e.dog);
            if (dog != null) list.add(dog);
        }
        return list;
    }

    /** Ruft einen Hund zum Spieler. Liegt er in einem nicht geladenen Chunk, wird der kurz geladen. */
    public static void call(ServerPlayer player, PfotenData.Entry entry, Runnable onFail) {
        withLoaded(player.server, entry, d -> {
            if (!player.hasDisconnected()) teleportToOwner(d, player);
        }, onFail);
    }

    /** Sucht einen Hund; ist sein Chunk nicht geladen, wird er kurz geladen. */
    public static void withLoaded(MinecraftServer server, PfotenData.Entry entry, java.util.function.Consumer<DogEntity> found, Runnable onFail) {
        DogEntity dog = loaded(entry.dog);
        if (dog != null) {
            found.accept(dog);
            return;
        }
        ServerLevel level = entry.level(server);
        if (level == null) {
            onFail.run();
            return;
        }
        int cx = ((int) Math.floor(entry.x)) >> 4, cz = ((int) Math.floor(entry.z)) >> 4;
        boolean wasForced = level.getForcedChunks().contains(net.minecraft.world.level.ChunkPos.asLong(cx, cz));
        level.setChunkForced(cx, cz, true);
        int[] tries = {0};
        Fx.repeat(2, 5, () -> {
            DogEntity d = loaded(entry.dog);
            boolean done = d != null || tries[0]++ > 40;
            if (!done) return true;
            if (!wasForced) level.setChunkForced(cx, cz, false);
            if (d != null) found.accept(d);
            else onFail.run();
            return false;
        });
    }

    public static void teleportToOwner(DogEntity dog, ServerPlayer player) {
        DogData d = dog.data();
        if (d.mode() == DogData.Mode.WACHE) DogBrain.setMode(dog, DogData.Mode.FOLGEN);
        DogBrain.sit(dog, false);
        if (d.mode() == DogData.Mode.SITZ) d.mode(DogData.Mode.FOLGEN);
        Vec3 look = player.getLookAngle();
        Vec3 back = new Vec3(look.x, 0, look.z);
        back = back.lengthSqr() < 1e-4 ? Vec3.ZERO : back.normalize().scale(-1.2);
        Vec3 target = player.position().add(back);
        UUID before = dog.getUUID();
        dog.getNavigation().stop();
        dog.teleportTo(player.serverLevel(), target.x, target.y, target.z, Set.of(), player.getYRot(), 0);
        DogEntity now = loaded(before);
        if (now != null) {
            Fx.particle(now, ParticleTypes.CLOUD, 0.4, 12, 0.3, 0.02);
            Fx.sound(now, SoundEvents.WOLF_AMBIENT, 1f, 1.1f);
        }
    }

    public static String sizeText(Breed b) {
        if (b.scale() < 0.65) return "Klein";
        if (b.scale() < 0.95) return "Mittel";
        if (b.scale() < 1.3) return "Groß";
        return "Riesig";
    }

    // ------------------------------------------------------------------ Bezahlen

    public static int adoptionCost(Breed b) {
        return Math.max(0, switch (b.tier()) {
            case GEWOEHNLICH -> Config.PREIS_GEWOEHNLICH.get();
            case SELTEN -> Config.PREIS_SELTEN.get();
            case EPISCH -> Config.PREIS_EPISCH.get();
        });
    }

    public static Item currency() {
        ResourceLocation id = ResourceLocation.tryParse(Config.WAEHRUNG.get().toLowerCase(java.util.Locale.ROOT));
        Item item = id == null ? null : BuiltInRegistries.ITEM.get(id);
        return item == null || item == Items.AIR ? Items.EMERALD : item;
    }

    public static String currencyName() {
        Item c = currency();
        if (c == Items.EMERALD) return "Smaragd";
        if (c == Items.DIAMOND) return "Diamant";
        if (c == Items.GOLD_INGOT) return "Goldbarren";
        if (c == Items.IRON_INGOT) return "Eisenbarren";
        if (c == Items.BONE) return "Knochen";
        return new ItemStack(c).getHoverName().getString();
    }

    public static boolean canTakeAnotherDog(ServerPlayer player) {
        int max = Config.MAX_HUNDE.get();
        return max <= 0 || player.hasPermissions(2) || PfotenData.get().count(player.getUUID()) < max;
    }

    public static int countCurrency(ServerPlayer player) {
        int n = 0;
        Item c = currency();
        for (ItemStack it : player.getInventory().items) if (it.is(c) && !it.hasTag()) n += it.getCount();
        return n;
    }

    public static boolean takeCurrency(ServerPlayer player, int amount) {
        if (amount <= 0) return true;
        if (countCurrency(player) < amount) return false;
        Item c = currency();
        int left = amount;
        for (ItemStack it : player.getInventory().items) {
            if (left <= 0) break;
            if (!it.is(c) || it.hasTag()) continue;
            int take = Math.min(left, it.getCount());
            it.shrink(take);
            left -= take;
        }
        player.inventoryMenu.broadcastChanges();
        return left == 0;
    }

    public static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack) && !stack.isEmpty()) player.drop(stack, false);
    }

    // ------------------------------------------------------------------ Tod

    public static void onDeath(DogEntity dog, DamageSource source) {
        DogData d = dog.data();
        de.pfotenfreunde.soul.Souls.onDeath(dog);
        PfotenData.get().remove(dog.getUUID());
        Care.forget(dog.getUUID());
        DogBrain.forget(dog);
        Training.stopFor(dog);
        de.pfotenfreunde.contract.Contracts.voidFor(dog.getUUID());
        ServerPlayer owner = owner(dog);
        if (owner != null) {
            Entity killer = source.getEntity();
            String cause = killer != null ? "(" + killer.getName().getString() + ")" : "(" + source.getMsgId() + ")";
            Ui.send(owner, "<#FF6B6B>💔 " + Ui.esc(d.name()) + " (" + dog.breed().name() + ", Lv " + d.totalLevel()
                    + ") ist gestorben.</#FF6B6B> <dark_gray>" + Ui.esc(cause));
        }
    }
}
