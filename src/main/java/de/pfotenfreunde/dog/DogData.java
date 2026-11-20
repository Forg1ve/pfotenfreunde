package de.pfotenfreunde.dog;

import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Wolf;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** Sicht auf die Daten eines Hundes. Alles liegt im PersistentDataContainer des Wolfs. */
public final class DogData {

    public enum Mode { FOLGEN, SITZ, WACHE }

    private static NamespacedKey kBreed, kName, kHunger, kMood, kEnergy, kBond, kMode, kGuard, kBorn, kFetch, kTrainings,
            kEscort, kAura, kEffects, kArmor, kRide, kHeel;
    private static final Map<Skill, NamespacedKey> kSkill = new EnumMap<>(Skill.class);

    public static void init(Plugin plugin) {
        kBreed = new NamespacedKey(plugin, "breed");
        kName = new NamespacedKey(plugin, "name");
        kHunger = new NamespacedKey(plugin, "hunger");
        kMood = new NamespacedKey(plugin, "mood");
        kEnergy = new NamespacedKey(plugin, "energy");
        kBond = new NamespacedKey(plugin, "bond");
        kMode = new NamespacedKey(plugin, "mode");
        kGuard = new NamespacedKey(plugin, "guard");
        kBorn = new NamespacedKey(plugin, "born");
        kFetch = new NamespacedKey(plugin, "fetch");
        kTrainings = new NamespacedKey(plugin, "trainings");
        kEscort = new NamespacedKey(plugin, "escort");
        kHeel = new NamespacedKey(plugin, "heel");
        kAura = new NamespacedKey(plugin, "aura");
        kEffects = new NamespacedKey(plugin, "effects");
        kArmor = new NamespacedKey(plugin, "armor");
        kRide = new NamespacedKey(plugin, "ride");
        for (Skill s : Skill.values()) kSkill.put(s, new NamespacedKey(plugin, "xp_" + s.key()));
    }

    private final Wolf wolf;
    private final PersistentDataContainer pdc;

    public DogData(Wolf wolf) {
        this.wolf = wolf;
        this.pdc = wolf.getPersistentDataContainer();
    }

    public static boolean isDog(Wolf wolf) {
        return wolf.getPersistentDataContainer().has(kBreed, PersistentDataType.STRING);
    }

    public Wolf wolf() {
        return wolf;
    }

    public Breed breed() {
        Breed b = Breeds.byId(pdc.get(kBreed, PersistentDataType.STRING));
        return b != null ? b : Breeds.byId("mischling");
    }

    public void breed(Breed breed) {
        pdc.set(kBreed, PersistentDataType.STRING, breed.id());
    }

    public String name() {
        return pdc.getOrDefault(kName, PersistentDataType.STRING, breed().name());
    }

    public void name(String name) {
        pdc.set(kName, PersistentDataType.STRING, name);
    }

    private int getInt(NamespacedKey key, int def) {
        return pdc.getOrDefault(key, PersistentDataType.INTEGER, def);
    }

    private void setStat(NamespacedKey key, int value) {
        pdc.set(key, PersistentDataType.INTEGER, Math.max(0, Math.min(100, value)));
    }

    public int hunger() { return getInt(kHunger, 80); }
    public void hunger(int v) { setStat(kHunger, v); }
    public int mood() { return getInt(kMood, 70); }
    public void mood(int v) { setStat(kMood, v); }
    public int energy() { return getInt(kEnergy, 100); }
    public void energy(int v) { setStat(kEnergy, v); }
    public int bond() { return getInt(kBond, 10); }
    public void bond(int v) { setStat(kBond, v); }

    public int trainings() { return getInt(kTrainings, 0); }
    public void addTraining() { pdc.set(kTrainings, PersistentDataType.INTEGER, trainings() + 1); }

    public boolean fetchEnabled() {
        return pdc.getOrDefault(kFetch, PersistentDataType.BOOLEAN, true);
    }

    public void fetchEnabled(boolean value) {
        pdc.set(kFetch, PersistentDataType.BOOLEAN, value);
    }

    /** Begleitschutz: greift beim Folgen Monster rund um den Besitzer an. */
    /** "Bei Fuß": bleibt eng an der Seite des Besitzers (Zusatz zu "Folgen"). */
    public boolean heel() {
        return pdc.getOrDefault(kHeel, PersistentDataType.BOOLEAN, false);
    }

    public void heel(boolean value) {
        pdc.set(kHeel, PersistentDataType.BOOLEAN, value);
    }

    public boolean escort() {
        return pdc.getOrDefault(kEscort, PersistentDataType.BOOLEAN, false);
    }

    public void escort(boolean value) {
        pdc.set(kEscort, PersistentDataType.BOOLEAN, value);
    }

    /** Reitmodus (groß und reitbar). */
    public boolean ride() {
        return pdc.getOrDefault(kRide, PersistentDataType.BOOLEAN, false);
    }

    public void ride(boolean value) {
        pdc.set(kRide, PersistentDataType.BOOLEAN, value);
    }

    /** Aura-Modus aktiv. */
    public boolean aura() {
        return pdc.getOrDefault(kAura, PersistentDataType.BOOLEAN, false);
    }

    public void aura(boolean value) {
        pdc.set(kAura, PersistentDataType.BOOLEAN, value);
    }

    /** Aktive Trank-Effekte (Namen aus {@link Elixir}). */
    public java.util.List<Elixir> effects() {
        String raw = pdc.getOrDefault(kEffects, PersistentDataType.STRING, "");
        java.util.List<Elixir> list = new java.util.ArrayList<>();
        for (String s : raw.split(",")) {
            Elixir e = Elixir.byName(s);
            if (e != null && !list.contains(e)) list.add(e);
        }
        return list;
    }

    public void effects(java.util.List<Elixir> list) {
        StringBuilder sb = new StringBuilder();
        for (Elixir e : list) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.name());
        }
        pdc.set(kEffects, PersistentDataType.STRING, sb.toString());
    }

    /** Freigeschaltete Effekt-Plätze (1 bis 4), abhängig von Elixiere-Stufe UND Gesamtstufe. */
    public int effectSlots() {
        int e = level(Skill.ELIXIERE), lv = totalLevel();
        int slots = 1;
        if (e >= 2 && lv >= 8) slots = 2;
        if (e >= 4 && lv >= 18) slots = 3;
        if (e >= 5 && lv >= 30) slots = 4;
        return slots;
    }

    public static int maxArmor(int robustLevel) {
        return 2 + 3 * robustLevel;
    }

    public int maxArmor() {
        return maxArmor(level(Skill.ROBUSTHEIT));
    }

    /** Aktuelle Rüstungspunkte (sinken bei Treffern, regenerieren außerhalb des Kampfes). */
    public double armor() {
        return pdc.getOrDefault(kArmor, PersistentDataType.DOUBLE, (double) maxArmor());
    }

    public void armor(double value) {
        pdc.set(kArmor, PersistentDataType.DOUBLE, Math.max(0, Math.min(maxArmor(), value)));
    }

    public int xp(Skill skill) {
        return getInt(kSkill.get(skill), 0);
    }

    public void xp(Skill skill, int value) {
        int max = Skill.xpForLevel(Skill.MAX_LEVEL);
        pdc.set(kSkill.get(skill), PersistentDataType.INTEGER, Math.max(0, Math.min(max, value)));
    }

    public int level(Skill skill) {
        return Skill.levelFor(xp(skill));
    }

    /** Gesamtstufe = Summe aller Fähigkeitsstufen. */
    public int totalLevel() {
        int sum = 0;
        for (Skill s : Skill.values()) sum += level(s);
        return sum;
    }

    /** Höchste Stufe, die eine Fähigkeit aktuell erreichen darf. */
    public int cap(Skill skill) {
        if (skill == Skill.GEHORSAM) return Skill.MAX_LEVEL;
        return Math.min(Skill.MAX_LEVEL, level(Skill.GEHORSAM) + 2);
    }

    public Mode mode() {
        try {
            return Mode.valueOf(pdc.getOrDefault(kMode, PersistentDataType.STRING, "FOLGEN").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Mode.FOLGEN;
        }
    }

    public void mode(Mode mode) {
        pdc.set(kMode, PersistentDataType.STRING, mode.name());
    }

    public Location guardPos() {
        String s = pdc.get(kGuard, PersistentDataType.STRING);
        if (s == null) return null;
        String[] p = s.split(";");
        if (p.length != 4) return null;
        World w = Bukkit.getWorld(p[0]);
        if (w == null) return null;
        return new Location(w, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]));
    }

    public void guardPos(Location loc) {
        pdc.set(kGuard, PersistentDataType.STRING,
                loc.getWorld().getName() + ";" + loc.getX() + ";" + loc.getY() + ";" + loc.getZ());
    }

    public long born() {
        return pdc.getOrDefault(kBorn, PersistentDataType.LONG, System.currentTimeMillis());
    }

    public void born(long time) {
        pdc.set(kBorn, PersistentDataType.LONG, time);
    }

    /** Alter als lesbarer Text. */
    public String ageText() {
        long days = (System.currentTimeMillis() - born()) / 86_400_000L;
        if (days < 1) return "seit heute bei dir";
        if (days == 1) return "seit 1 Tag bei dir";
        return "seit " + days + " Tagen bei dir";
    }
}
