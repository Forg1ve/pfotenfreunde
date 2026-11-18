package de.pfotenfreunde.dog;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Wolf;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Verzeichnis: welcher Spieler besitzt welche Hunde (inkl. letzter Position).
 * Nötig, um Hunde in nicht geladenen Chunks zu finden und aufzulisten.
 */
public final class DogIndex {

    public static final class Entry {
        public final UUID dog;
        public final UUID owner;
        public String name;
        public String breed;
        public int level;
        public int obedience;
        /** Kommt dieser Hund, wenn man alle ruft (Pfeife, /hund rufen)? Dauerhaft, bis man es umstellt. */
        public boolean callable = true;
        public String world;
        public double x, y, z;

        Entry(UUID dog, UUID owner) {
            this.dog = dog;
            this.owner = owner;
        }

        public Location location() {
            World w = world == null ? null : Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z);
        }
    }

    private final File file;
    private final Logger logger;
    private final Map<UUID, Entry> byDog = new LinkedHashMap<>();
    private boolean dirty;

    public DogIndex(File file, Logger logger) {
        this.file = file;
        this.logger = logger;
        load();
    }

    private void load() {
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection dogs = yml.getConfigurationSection("hunde");
        if (dogs == null) return;
        for (String key : dogs.getKeys(false)) {
            ConfigurationSection s = dogs.getConfigurationSection(key);
            if (s == null) continue;
            try {
                Entry e = new Entry(UUID.fromString(key), UUID.fromString(s.getString("besitzer", "")));
                e.name = s.getString("name", "Hund");
                e.breed = s.getString("rasse", "mischling");
                e.level = s.getInt("stufe");
                e.obedience = s.getInt("gehorsam");
                e.callable = s.getBoolean("rufbar", true);
                e.world = s.getString("welt");
                e.x = s.getDouble("x");
                e.y = s.getDouble("y");
                e.z = s.getDouble("z");
                byDog.put(e.dog, e);
            } catch (IllegalArgumentException ex) {
                logger.warning("Ungültiger Eintrag in hunde.yml: " + key);
            }
        }
    }

    public void save() {
        if (!dirty) return;
        YamlConfiguration yml = new YamlConfiguration();
        for (Entry e : byDog.values()) {
            String p = "hunde." + e.dog + ".";
            yml.set(p + "besitzer", e.owner.toString());
            yml.set(p + "name", e.name);
            yml.set(p + "rasse", e.breed);
            yml.set(p + "stufe", e.level);
            yml.set(p + "gehorsam", e.obedience);
            yml.set(p + "rufbar", e.callable);
            yml.set(p + "welt", e.world);
            yml.set(p + "x", Math.round(e.x * 10) / 10.0);
            yml.set(p + "y", Math.round(e.y * 10) / 10.0);
            yml.set(p + "z", Math.round(e.z * 10) / 10.0);
        }
        try {
            yml.save(file);
            dirty = false;
        } catch (IOException ex) {
            logger.warning("Konnte hunde.yml nicht speichern: " + ex.getMessage());
        }
    }

    public void update(Wolf wolf) {
        if (wolf.getOwnerUniqueId() == null || !DogData.isDog(wolf)) return;
        DogData d = new DogData(wolf);
        Entry e = byDog.get(wolf.getUniqueId());
        if (e == null || !e.owner.equals(wolf.getOwnerUniqueId())) {
            e = new Entry(wolf.getUniqueId(), wolf.getOwnerUniqueId());
            byDog.put(e.dog, e);
        }
        e.name = d.name();
        e.breed = d.breed().id();
        e.level = d.totalLevel();
        e.obedience = d.level(de.pfotenfreunde.breed.Skill.GEHORSAM);
        Location l = wolf.getLocation();
        e.world = l.getWorld().getName();
        e.x = l.getX();
        e.y = l.getY();
        e.z = l.getZ();
        dirty = true;
    }

    public void setCallable(UUID dog, boolean value) {
        Entry e = byDog.get(dog);
        if (e != null && e.callable != value) {
            e.callable = value;
            dirty = true;
        }
    }

    public void remove(UUID dog) {
        if (byDog.remove(dog) != null) dirty = true;
    }

    public Entry get(UUID dog) {
        return byDog.get(dog);
    }

    public List<Entry> of(UUID owner) {
        List<Entry> list = new ArrayList<>();
        for (Entry e : byDog.values()) if (e.owner.equals(owner)) list.add(e);
        return list;
    }

    public int count(UUID owner) {
        int n = 0;
        for (Entry e : byDog.values()) if (e.owner.equals(owner)) n++;
        return n;
    }

    public Collection<Entry> all() {
        return byDog.values();
    }
}
