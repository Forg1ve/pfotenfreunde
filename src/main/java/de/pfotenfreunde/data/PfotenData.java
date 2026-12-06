package de.pfotenfreunde.data;

import de.pfotenfreunde.breed.Skill;
import de.pfotenfreunde.dog.DogData;
import de.pfotenfreunde.dog.DogEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Alles, was die Welt über Hunde wissen muss, auch wenn sie nicht geladen sind:
 * Verzeichnis (welcher Spieler besitzt welche Hunde, letzte Position), Verträge, Auszahlungen, Seelen.
 * Gespeichert in world/data/pfotenfreunde.dat.
 */
public final class PfotenData extends SavedData {

    public static final class Entry {
        public final UUID dog;
        public final UUID owner;
        public String name = "Hund";
        public String breed = "mischling";
        public int level;
        public int obedience;
        /** Kommt dieser Hund, wenn man alle ruft (Pfeife, /hund rufen)? */
        public boolean callable = true;
        public String dim;
        public double x, y, z;

        Entry(UUID dog, UUID owner) {
            this.dog = dog;
            this.owner = owner;
        }

        public ServerLevel level(MinecraftServer server) {
            if (dim == null) return null;
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(dim));
            return server.getLevel(key);
        }

        public Vec3 pos() {
            return new Vec3(x, y, z);
        }
    }

    private final Map<UUID, Entry> byDog = new LinkedHashMap<>();
    /** Freie Bereiche für Verträge, Seelen usw. */
    private final CompoundTag sections = new CompoundTag();

    public static PfotenData get() {
        return get(ServerLifecycleHooks.getCurrentServer());
    }

    public static PfotenData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(PfotenData::load, PfotenData::new, "pfotenfreunde");
    }

    private static PfotenData load(CompoundTag tag) {
        PfotenData d = new PfotenData();
        ListTag list = tag.getList("hunde", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            if (!c.hasUUID("dog") || !c.hasUUID("owner")) continue;
            Entry e = new Entry(c.getUUID("dog"), c.getUUID("owner"));
            e.name = c.getString("name");
            e.breed = c.getString("breed");
            e.level = c.getInt("level");
            e.obedience = c.getInt("obedience");
            e.callable = !c.contains("callable") || c.getBoolean("callable");
            e.dim = c.contains("dim") ? c.getString("dim") : null;
            e.x = c.getDouble("x");
            e.y = c.getDouble("y");
            e.z = c.getDouble("z");
            d.byDog.put(e.dog, e);
        }
        CompoundTag s = tag.getCompound("sections");
        for (String k : s.getAllKeys()) d.sections.put(k, s.get(k).copy());
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Entry e : byDog.values()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("dog", e.dog);
            c.putUUID("owner", e.owner);
            c.putString("name", e.name);
            c.putString("breed", e.breed);
            c.putInt("level", e.level);
            c.putInt("obedience", e.obedience);
            c.putBoolean("callable", e.callable);
            if (e.dim != null) c.putString("dim", e.dim);
            c.putDouble("x", e.x);
            c.putDouble("y", e.y);
            c.putDouble("z", e.z);
            list.add(c);
        }
        tag.put("hunde", list);
        tag.put("sections", sections.copy());
        return tag;
    }

    /** Ein frei nutzbarer Bereich (Änderungen danach mit {@link #setDirty()} markieren). */
    public CompoundTag section(String key) {
        if (!sections.contains(key, Tag.TAG_COMPOUND)) sections.put(key, new CompoundTag());
        return sections.getCompound(key);
    }

    // ------------------------------------------------------------------ Hunde-Verzeichnis

    public void update(DogEntity dog) {
        UUID owner = dog.getOwnerUUID();
        if (owner == null) return;
        DogData d = dog.data();
        Entry e = byDog.get(dog.getUUID());
        if (e == null || !e.owner.equals(owner)) {
            e = new Entry(dog.getUUID(), owner);
            e.callable = true;
            byDog.put(e.dog, e);
        }
        e.name = d.name();
        e.breed = dog.breed().id();
        e.level = d.totalLevel();
        e.obedience = d.level(Skill.GEHORSAM);
        e.dim = dog.level().dimension().location().toString();
        e.x = dog.getX();
        e.y = dog.getY();
        e.z = dog.getZ();
        setDirty();
    }

    public void setCallable(UUID dog, boolean value) {
        Entry e = byDog.get(dog);
        if (e != null && e.callable != value) {
            e.callable = value;
            setDirty();
        }
    }

    public void remove(UUID dog) {
        if (byDog.remove(dog) != null) setDirty();
    }

    /** Neue UUID nach einem Dimensionswechsel übernehmen. */
    public void rename(UUID from, UUID to) {
        Entry old = byDog.remove(from);
        if (old == null) return;
        Entry e = new Entry(to, old.owner);
        e.name = old.name;
        e.breed = old.breed;
        e.level = old.level;
        e.obedience = old.obedience;
        e.callable = old.callable;
        e.dim = old.dim;
        e.x = old.x;
        e.y = old.y;
        e.z = old.z;
        byDog.put(to, e);
        setDirty();
    }

    public Entry entry(UUID dog) {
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
