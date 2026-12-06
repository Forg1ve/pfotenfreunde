package de.pfotenfreunde.dog;

import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.breed.Skill;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Sicht auf die Daten eines Hundes. Alles liegt im NBT des Hundes ("Pfoten"). */
public final class DogData {

    public enum Mode { FOLGEN, SITZ, WACHE }

    private final DogEntity dog;
    private final CompoundTag t;

    public DogData(DogEntity dog) {
        this.dog = dog;
        this.t = dog.pfoten();
    }

    public DogEntity dog() {
        return dog;
    }

    public Breed breed() {
        return dog.breed();
    }

    public String name() {
        return t.contains("name") ? t.getString("name") : breed().name();
    }

    public void name(String name) {
        t.putString("name", name);
    }

    private int getInt(String key, int def) {
        return t.contains(key) ? t.getInt(key) : def;
    }

    private void setStat(String key, int value) {
        t.putInt(key, Math.max(0, Math.min(100, value)));
    }

    private boolean getBool(String key, boolean def) {
        return t.contains(key) ? t.getBoolean(key) : def;
    }

    public int hunger() { return getInt("hunger", 80); }
    public void hunger(int v) { setStat("hunger", v); }
    public int mood() { return getInt("mood", 70); }
    public void mood(int v) { setStat("mood", v); }
    public int energy() { return getInt("energy", 100); }
    public void energy(int v) { setStat("energy", v); }
    public int bond() { return getInt("bond", 10); }
    public void bond(int v) { setStat("bond", v); }

    public int trainings() { return getInt("trainings", 0); }
    public void addTraining() { t.putInt("trainings", trainings() + 1); }

    public boolean fetchEnabled() { return getBool("fetch", true); }
    public void fetchEnabled(boolean v) { t.putBoolean("fetch", v); }

    /** "Bei Fuß": bleibt eng an der Seite des Besitzers (Zusatz zu "Folgen"). */
    public boolean heel() { return getBool("heel", false); }
    public void heel(boolean v) { t.putBoolean("heel", v); }

    /** Begleitschutz: greift beim Folgen Monster rund um den Besitzer an. */
    public boolean escort() { return getBool("escort", false); }
    public void escort(boolean v) { t.putBoolean("escort", v); }

    /** Reitmodus (groß und reitbar). Wird zusätzlich an die Clients synchronisiert. */
    public boolean ride() { return dog.isRideMode(); }
    public void ride(boolean v) { dog.setRideMode(v); }

    public boolean aura() { return getBool("aura", false); }
    public void aura(boolean v) { t.putBoolean("aura", v); }

    public List<Elixir> effects() {
        List<Elixir> list = new ArrayList<>();
        for (String s : t.getString("effects").split(",")) {
            Elixir e = Elixir.byName(s);
            if (e != null && !list.contains(e)) list.add(e);
        }
        return list;
    }

    public void effects(List<Elixir> list) {
        StringBuilder sb = new StringBuilder();
        for (Elixir e : list) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.name());
        }
        t.putString("effects", sb.toString());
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

    public double armor() {
        return t.contains("armor") ? t.getDouble("armor") : maxArmor();
    }

    public void armor(double value) {
        t.putDouble("armor", Math.max(0, Math.min(maxArmor(), value)));
    }

    public int xp(Skill skill) {
        return getInt("xp_" + skill.key(), 0);
    }

    public void xp(Skill skill, int value) {
        int max = Skill.xpForLevel(Skill.MAX_LEVEL);
        t.putInt("xp_" + skill.key(), Math.max(0, Math.min(max, value)));
    }

    public int level(Skill skill) {
        return Skill.levelFor(xp(skill));
    }

    public int totalLevel() {
        int sum = 0;
        for (Skill s : Skill.values()) sum += level(s);
        return sum;
    }

    public int cap(Skill skill) {
        if (skill == Skill.GEHORSAM) return Skill.MAX_LEVEL;
        return Math.min(Skill.MAX_LEVEL, level(Skill.GEHORSAM) + 2);
    }

    public Mode mode() {
        try {
            return Mode.valueOf(t.contains("mode") ? t.getString("mode").toUpperCase(Locale.ROOT) : "FOLGEN");
        } catch (IllegalArgumentException e) {
            return Mode.FOLGEN;
        }
    }

    public void mode(Mode mode) {
        t.putString("mode", mode.name());
    }

    /** Wachposten (immer in der Dimension, in der der Hund steht). */
    public Vec3 guardPos() {
        if (!t.contains("guard")) return null;
        CompoundTag g = t.getCompound("guard");
        if (!g.getString("dim").equals(dog.level().dimension().location().toString())) return null;
        return new Vec3(g.getDouble("x"), g.getDouble("y"), g.getDouble("z"));
    }

    public void guardPos(Vec3 pos) {
        CompoundTag g = new CompoundTag();
        g.putString("dim", dog.level().dimension().location().toString());
        g.putDouble("x", pos.x);
        g.putDouble("y", pos.y);
        g.putDouble("z", pos.z);
        t.put("guard", g);
    }

    public BlockPos guardBlock() {
        Vec3 v = guardPos();
        return v == null ? null : BlockPos.containing(v);
    }

    public long born() {
        return t.contains("born") ? t.getLong("born") : System.currentTimeMillis();
    }

    public void born(long time) {
        t.putLong("born", time);
    }

    public String ageText() {
        long days = (System.currentTimeMillis() - born()) / 86_400_000L;
        if (days < 1) return "seit heute bei dir";
        if (days == 1) return "seit 1 Tag bei dir";
        return "seit " + days + " Tagen bei dir";
    }

    public static Breed breedOr(String id) {
        Breed b = Breeds.byId(id);
        return b != null ? b : Breeds.byId("mischling");
    }
}
