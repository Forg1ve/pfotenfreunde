package de.pfotenfreunde.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.pfotenfreunde.Pfotenfreunde;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ein in Blender gebautes Hundemodell (assets/pfotenfreunde/dogmodels/&lt;rasse&gt;.json),
 * exportiert von tools/blender/dog_shapes.py. Koordinaten in Modellpixeln (y nach unten, Kopf bei -z).
 */
public record DogModelData(String breed, int texW, int texH, List<Bone> bones, float frontLeg, float hindLeg, float[] mouth,
                           float height, float length) {

    public record Cube(String kind, float[] origin, int[] size, int[] uv, float inflate) {
    }

    public record Bone(String name, String parent, float[] offset, float[] rotation, List<Cube> cubes) {
    }

    public static Optional<DogModelData> load(String breed) {
        ResourceLocation loc = new ResourceLocation(Pfotenfreunde.MODID, "dogmodels/" + breed + ".json");
        Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(loc);
        if (res.isEmpty()) return Optional.empty();
        try (Reader r = res.get().openAsReader()) {
            return Optional.of(parse(JsonParser.parseReader(r).getAsJsonObject()));
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("Pfotenfreunde").error("Hundemodell {} konnte nicht geladen werden", loc, e);
            return Optional.empty();
        }
    }

    private static float[] floats(JsonArray a) {
        float[] f = new float[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
        return f;
    }

    private static int[] ints(JsonArray a) {
        int[] f = new int[a.size()];
        for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsInt();
        return f;
    }

    static DogModelData parse(JsonObject o) {
        JsonArray tex = o.getAsJsonArray("texture");
        List<Bone> bones = new ArrayList<>();
        for (JsonElement be : o.getAsJsonArray("bones")) {
            JsonObject b = be.getAsJsonObject();
            List<Cube> cubes = new ArrayList<>();
            for (JsonElement ce : b.getAsJsonArray("cubes")) {
                JsonObject c = ce.getAsJsonObject();
                cubes.add(new Cube(c.get("kind").getAsString(), floats(c.getAsJsonArray("origin")), ints(c.getAsJsonArray("size")),
                        ints(c.getAsJsonArray("uv")), c.has("inflate") ? c.get("inflate").getAsFloat() : 0f));
            }
            String parent = b.has("parent") && !b.get("parent").isJsonNull() ? b.get("parent").getAsString() : null;
            bones.add(new Bone(b.get("name").getAsString(), parent, floats(b.getAsJsonArray("offset")),
                    floats(b.getAsJsonArray("rotation")), cubes));
        }
        JsonObject rig = o.getAsJsonObject("rig");
        return new DogModelData(o.has("breed") ? o.get("breed").getAsString() : "?", tex.get(0).getAsInt(), tex.get(1).getAsInt(), bones,
                rig.get("frontLeg").getAsFloat(), rig.get("hindLeg").getAsFloat(), floats(rig.getAsJsonArray("mouth")),
                rig.has("height") ? rig.get("height").getAsFloat() : 0f, rig.has("length") ? rig.get("length").getAsFloat() : 0f);
    }

    public Bone bone(String name) {
        for (Bone b : bones) if (b.name.equals(name)) return b;
        return null;
    }
}
