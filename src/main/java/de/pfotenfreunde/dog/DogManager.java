package de.pfotenfreunde.dog;

import de.pfotenfreunde.PfotenBootstrap;
import de.pfotenfreunde.Pfotenfreunde;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.gui.Ui;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Zentrale Logik rund um Hunde: erschaffen, Werte, Erfahrung, Namen. */
public final class DogManager {

    private static final DyeColor[] COLLARS = {DyeColor.RED, DyeColor.BLUE, DyeColor.LIME, DyeColor.ORANGE,
            DyeColor.PURPLE, DyeColor.PINK, DyeColor.CYAN, DyeColor.YELLOW};

    private final Pfotenfreunde plugin;

    public DogManager(Pfotenfreunde plugin) {
        this.plugin = plugin;
    }

    public DogIndex index() {
        return plugin.index();
    }

    // ------------------------------------------------------------------ Erschaffen

    /** Macht aus einem Wolf einen Rassehund des Spielers. */
    public DogData makeDog(Wolf wolf, Breed breed, Player owner, String name) {
        wolf.setTamed(true);
        wolf.setOwner(owner);
        DogData d = new DogData(wolf);
        d.breed(breed);
        d.name(name == null || name.isBlank() ? breed.name() : name);
        d.hunger(85);
        d.mood(80);
        d.energy(100);
        d.bond(15);
        d.mode(DogData.Mode.FOLGEN);
        d.born(System.currentTimeMillis());
        applyLook(wolf, breed);
        wolf.setCollarColor(COLLARS[ThreadLocalRandom.current().nextInt(COLLARS.length)]);
        wolf.setPersistent(true);
        applyAttributes(wolf);
        wolf.setHealth(maxHealth(wolf));
        updateName(wolf);
        index().update(wolf);
        return d;
    }

    public void applyLook(Wolf wolf, Breed breed) {
        try {
            Wolf.Variant variant = RegistryAccess.registryAccess().getRegistry(RegistryKey.WOLF_VARIANT)
                    .get(PfotenBootstrap.variantKey(breed));
            if (variant != null) wolf.setVariant(variant);
            Wolf.SoundVariant sound = RegistryAccess.registryAccess().getRegistry(RegistryKey.WOLF_SOUND_VARIANT)
                    .get(Key.key("minecraft", breed.sound()));
            if (sound != null) wolf.setSoundVariant(sound);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Konnte Aussehen für " + breed.id() + " nicht setzen: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ Werte

    public void applyAttributes(Wolf wolf) {
        DogData d = new DogData(wolf);
        Breed b = d.breed();
        setBase(wolf, Attribute.SCALE, d.ride() && wolf.isAdult() ? RideManager.rideScale(b) : b.scale());
        setBase(wolf, Attribute.MAX_HEALTH, b.health() + 4 * d.level(Skill.ROBUSTHEIT));
        setBase(wolf, Attribute.MOVEMENT_SPEED, 0.3 * b.speed() * (1 + 0.06 * d.level(Skill.BEI_FUSS)));
        setBase(wolf, Attribute.ATTACK_DAMAGE, b.damage() + d.level(Skill.KAMPF));
        setBase(wolf, Attribute.ATTACK_KNOCKBACK, d.level(Skill.KAMPF) >= 4 ? 0.8 : 0.0);
        // große Hunde kommen besser über Blöcke, kleine bleiben flink
        setBase(wolf, Attribute.STEP_HEIGHT, d.ride() ? 1.6 : b.scale() >= 1.3 ? 1.1 : 0.6);
        if (wolf.getHealth() > maxHealth(wolf)) wolf.setHealth(maxHealth(wolf));
        applyArmor(wolf);
    }

    /** Rüstungspunkte als Armor-Attribut (Basiswert, getragene Wolfsrüstung kommt obendrauf). */
    public void applyArmor(Wolf wolf) {
        DogData d = new DogData(wolf);
        d.armor(d.armor()); // auf aktuelles Maximum begrenzen
        setBase(wolf, Attribute.ARMOR, d.armor());
    }

    private static void setBase(Wolf wolf, Attribute attribute, double value) {
        AttributeInstance inst = wolf.getAttribute(attribute);
        if (inst != null) inst.setBaseValue(value);
    }

    public static double maxHealth(Wolf wolf) {
        AttributeInstance inst = wolf.getAttribute(Attribute.MAX_HEALTH);
        return inst == null ? 20 : inst.getValue();
    }

    public void updateName(Wolf wolf) {
        DogData d = new DogData(wolf);
        Breed b = d.breed();
        wolf.customName(Ui.mm("<" + b.textColor() + ">" + Ui.esc(d.name()) + "</" + b.textColor() + "> <dark_gray>·</dark_gray> <#FFD36B>Lv " + d.totalLevel()));
        wolf.setCustomNameVisible(plugin.getConfig().getBoolean("namen-immer-sichtbar", false));
    }

    // ------------------------------------------------------------------ Erfahrung

    /**
     * Gibt Erfahrung in einer Fähigkeit. Berücksichtigt Talent, Bindung und die Obergrenze durch Gehorsam.
     *
     * @return tatsächlich vergebene XP
     */
    public int addXp(Wolf wolf, Skill skill, double baseAmount, boolean applyTalent) {
        DogData d = new DogData(wolf);
        int before = d.level(skill);
        int cap = d.cap(skill);
        int capXp = Skill.xpForLevel(cap);
        int current = d.xp(skill);
        if (current >= capXp) return 0;
        double amount = baseAmount;
        if (applyTalent) amount *= d.breed().talentMultiplier(skill);
        amount *= 1 + d.bond() / 250.0;
        int gained = (int) Math.max(1, Math.round(amount));
        gained = Math.min(gained, capXp - current);
        d.xp(skill, current + gained);
        int after = d.level(skill);
        if (after > before) onLevelUp(wolf, skill, after);
        return gained;
    }

    private void onLevelUp(Wolf wolf, Skill skill, int level) {
        DogData d = new DogData(wolf);
        applyAttributes(wolf);
        updateName(wolf);
        index().update(wolf);
        Location loc = wolf.getLocation().add(0, wolf.getHeight() + 0.3, 0);
        wolf.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, loc, 40, 0.4, 0.4, 0.4, 0.25);
        wolf.getWorld().spawnParticle(Particle.HEART, loc, 6, 0.4, 0.2, 0.4, 0);
        Player owner = owner(wolf);
        if (owner != null) {
            owner.playSound(owner.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
            owner.showTitle(Title.title(
                    Ui.mm("<" + skill.color + "><b>" + skill.displayName + " " + roman(level) + "</b>"),
                    Ui.mm("<gray>" + Ui.esc(d.name()) + " ist besser geworden!"),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2200), Duration.ofMillis(500))));
            owner.sendMessage(Ui.msg("<white>" + Ui.esc(d.name()) + "</white> hat <" + skill.color + ">" + skill.displayName
                    + " Stufe " + level + "</" + skill.color + "> erreicht!" + levelHint(skill, level)));
        }
    }

    private static String levelHint(Skill skill, int level) {
        return switch (skill) {
            case GEHORSAM -> level == 1 ? " <dark_gray>(Bleib/Wache freigeschaltet)" : level == 2 ? " <dark_gray>(Pfeife ruft jetzt überall)" : "";
            case KUNSTSTUECKE -> " <dark_gray>(neues Kunststück: " + Tricks.Trick.values()[Math.min(level, 5) - 1].displayName + ")";
            case SPUERNASE -> level == 3 ? " <dark_gray>(wittert jetzt Erze)" : level == 5 ? " <dark_gray>(wittert Diamanten!)" : "";
            case APPORTIEREN -> level == 1 ? " <dark_gray>(sammelt jetzt Beute ein)" : "";
            case AURA -> level == 1 ? " <dark_gray>(Aura-Modus freigeschaltet)" : " <dark_gray>(vertreibt jetzt: " + Hostility.tierText(level) + ")";
            case ELIXIERE -> level == 2 || level == 4 || level == 5 ? " <dark_gray>(neuer Effekt-Platz, sobald die Gesamtstufe reicht)" : "";
            case ROBUSTHEIT -> " <dark_gray>(Rüstung jetzt " + DogData.maxArmor(level) + ")";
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

    public static Player owner(Wolf wolf) {
        UUID id = wolf.getOwnerUniqueId();
        return id == null ? null : Bukkit.getPlayer(id);
    }

    public static boolean isOwner(Wolf wolf, Player player) {
        return player.getUniqueId().equals(wolf.getOwnerUniqueId());
    }

    public Wolf loaded(UUID dog) {
        Entity e = Bukkit.getEntity(dog);
        return e instanceof Wolf w && w.isValid() && DogData.isDog(w) ? w : null;
    }

    /** Alle geladenen Hunde eines Spielers. */
    public List<Wolf> loadedDogs(UUID owner) {
        List<Wolf> list = new ArrayList<>();
        for (DogIndex.Entry e : index().of(owner)) {
            Wolf w = loaded(e.dog);
            if (w != null) list.add(w);
        }
        return list;
    }

    /** Ruft einen Hund zum Spieler (lädt notfalls den Chunk). */
    public void call(Player player, DogIndex.Entry entry, Runnable onFail) {
        Wolf wolf = loaded(entry.dog);
        if (wolf != null) {
            teleportToOwner(wolf, player);
            return;
        }
        Location last = entry.location();
        if (last == null) {
            onFail.run();
            return;
        }
        last.getWorld().getChunkAtAsync(last).thenAccept(chunk -> Bukkit.getScheduler().runTask(plugin, () -> {
            Wolf w = loaded(entry.dog);
            if (w != null && player.isOnline()) teleportToOwner(w, player);
            else onFail.run();
        }));
    }

    public void teleportToOwner(Wolf wolf, Player player) {
        DogData d = new DogData(wolf);
        if (d.mode() == DogData.Mode.WACHE) plugin.behavior().setMode(wolf, DogData.Mode.FOLGEN);
        wolf.setSitting(false);
        Location target = player.getLocation().clone();
        target.add(player.getLocation().getDirection().setY(0).normalize().multiply(-1.2));
        wolf.teleportAsync(target).thenRun(() -> {
            wolf.getWorld().spawnParticle(Particle.CLOUD, wolf.getLocation().add(0, 0.4, 0), 12, 0.3, 0.2, 0.3, 0.02);
            wolf.getWorld().playSound(wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1f, 1.1f);
        });
    }

    public static String sizeText(Breed b) {
        if (b.scale() < 0.65) return "Klein";
        if (b.scale() < 0.95) return "Mittel";
        if (b.scale() < 1.3) return "Groß";
        return "Riesig";
    }

    public int adoptionCost(Breed b) {
        String path = switch (b.tier()) {
            case GEWOEHNLICH -> "adoption.preis-gewoehnlich";
            case SELTEN -> "adoption.preis-selten";
            case EPISCH -> "adoption.preis-episch";
        };
        return Math.max(0, plugin.getConfig().getInt(path, b.tier().defaultCost));
    }

    public org.bukkit.Material currency() {
        org.bukkit.Material m = org.bukkit.Material.matchMaterial(plugin.getConfig().getString("adoption.waehrung", "EMERALD"));
        return m == null ? org.bukkit.Material.EMERALD : m;
    }

    public String currencyName() {
        return switch (currency()) {
            case EMERALD -> "Smaragd";
            case DIAMOND -> "Diamant";
            case GOLD_INGOT -> "Goldbarren";
            case IRON_INGOT -> "Eisenbarren";
            case BONE -> "Knochen";
            default -> currency().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        };
    }

    /** 0 oder weniger = unbegrenzt. */
    public int maxDogs() {
        return plugin.getConfig().getInt("adoption.max-hunde", 0);
    }

    public boolean canTakeAnotherDog(Player player) {
        int max = maxDogs();
        return max <= 0 || player.hasPermission("pfotenfreunde.unbegrenzt") || index().count(player.getUniqueId()) < max;
    }

    /** Zählt die Währung (nur normale Items ohne Plugin-Markierung). */
    public int countCurrency(Player player) {
        int n = 0;
        for (org.bukkit.inventory.ItemStack it : player.getInventory().getStorageContents()) {
            if (it != null && it.getType() == currency()) n += it.getAmount();
        }
        return n;
    }

    /** Zieht die Währung Stück für Stück ab und schickt das Inventar neu an den Client. */
    public boolean takeCurrency(Player player, int amount) {
        if (amount <= 0) return true;
        if (countCurrency(player) < amount) return false;
        org.bukkit.inventory.PlayerInventory inv = player.getInventory();
        org.bukkit.inventory.ItemStack[] contents = inv.getStorageContents();
        int left = amount;
        for (int i = 0; i < contents.length && left > 0; i++) {
            org.bukkit.inventory.ItemStack it = contents[i];
            if (it == null || it.getType() != currency()) continue;
            int take = Math.min(left, it.getAmount());
            it.setAmount(it.getAmount() - take);
            contents[i] = it.getAmount() <= 0 ? null : it;
            left -= take;
        }
        inv.setStorageContents(contents);
        player.updateInventory();
        return left == 0;
    }
}
