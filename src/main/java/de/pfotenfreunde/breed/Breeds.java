package de.pfotenfreunde.breed;

import static de.pfotenfreunde.breed.Breed.Tier.*;
import static de.pfotenfreunde.breed.Breed.talents;
import static de.pfotenfreunde.breed.Pattern.*;
import static de.pfotenfreunde.breed.Skill.*;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Alle Hunderassen des Plugins. */
public final class Breeds {

    private static final Map<String, Breed> BY_ID = new LinkedHashMap<>();

    private static final int BROWN_EYE = 0x3B2416;
    private static final int DARK_EYE = 0x1C120C;
    private static final int BLUE_EYE = 0x5FA8E8;
    private static final int AMBER_EYE = 0x8A5A1C;

    static {
        add(new Breed("labrador", "Labrador Retriever", GEWOEHNLICH, 1.05, 1.0, 34, 4,
                SOLID, 0xE2BF73, 0xEFD7A0, 0xB8914E, BROWN_EYE, false, 0.25, "classic",
                talents(APPORTIEREN, 3, GEHORSAM, 2), "Freundlich, verfressen und ein Apportier-Profi."));
        add(new Breed("golden", "Golden Retriever", SELTEN, 1.08, 1.0, 36, 4,
                SOLID, 0xD49A47, 0xEABF7A, 0xA9702E, BROWN_EYE, false, 0.55, "classic",
                talents(APPORTIEREN, 3, KUNSTSTUECKE, 2), "Goldenes Fell, goldenes Herz."));
        add(new Breed("schaeferhund", "Deutscher Schäferhund", SELTEN, 1.12, 1.05, 40, 5,
                SADDLE, 0xB57A3B, 0xD6A262, 0x28211D, BROWN_EYE, true, 0.35, "classic",
                talents(BEWACHEN, 3, GEHORSAM, 3, SPUERNASE, 2), "Der klassische Wach- und Diensthund."));
        add(new Breed("husky", "Siberian Husky", SELTEN, 1.05, 1.15, 36, 4,
                MASK, 0x70747C, 0xF0F0F2, 0x3F4248, BLUE_EYE, false, 0.45, "classic",
                talents(BEI_FUSS, 3, ROBUSTHEIT, 2), "Blaue Augen, unendliche Ausdauer."));
        add(new Breed("dackel", "Dackel", GEWOEHNLICH, 0.62, 0.95, 24, 3,
                SOLID, 0x9A4A22, 0xB4643A, 0x5E2A12, DARK_EYE, true, 0.15, "puppy",
                talents(SPUERNASE, 3, BEWACHEN, 2), "Kleiner Jäger mit großer Nase."));
        add(new Breed("beagle", "Beagle", GEWOEHNLICH, 0.78, 1.0, 28, 3,
                TRICOLOR, 0xBC7B3C, 0xF3EEE5, 0x2A2522, BROWN_EYE, false, 0.2, "classic",
                talents(SPUERNASE, 3, APPORTIEREN, 2), "Folgt jeder Spur bis ans Ende der Welt."));
        add(new Breed("bordercollie", "Border Collie", EPISCH, 0.95, 1.1, 32, 4,
                BICOLOR, 0x1F1F23, 0xF2F2F0, 0x111114, BROWN_EYE, false, 0.45, "classic",
                talents(GEHORSAM, 3, KUNSTSTUECKE, 3, BEI_FUSS, 2), "Der klügste Hund der Welt."));
        add(new Breed("pudel", "Pudel", SELTEN, 0.82, 1.0, 28, 3,
                SOLID, 0xF2EBDD, 0xFAF6EE, 0xD9CDB5, DARK_EYE, false, 0.9, "cute",
                talents(KUNSTSTUECKE, 3, GEHORSAM, 2), "Elegant, lockig und ein Showtalent."));
        add(new Breed("dalmatiner", "Dalmatiner", SELTEN, 1.02, 1.1, 34, 4,
                SPOTS, 0xF5F3EF, 0xFFFFFF, 0x1E1C1B, BROWN_EYE, false, 0.1, "classic",
                talents(BEI_FUSS, 2, ROBUSTHEIT, 2), "101 Punkte und keiner gleicht dem anderen."));
        add(new Breed("bernhardiner", "Bernhardiner", EPISCH, 1.38, 0.88, 50, 5,
                PATCHES, 0xF3EEE6, 0xFFFFFF, 0x9B4D22, BROWN_EYE, true, 0.5, "big",
                talents(ROBUSTHEIT, 3, BEWACHEN, 2), "Sanfter Riese und Lebensretter in den Bergen."));
        add(new Breed("rottweiler", "Rottweiler", SELTEN, 1.18, 0.98, 42, 6,
                POINTS, 0x1D1B1A, 0x8E4A1E, 0x0F0E0E, DARK_EYE, false, 0.15, "angry",
                talents(KAMPF, 3, BEWACHEN, 2), "Kraftpaket mit treuem Herzen."));
        add(new Breed("dobermann", "Dobermann", SELTEN, 1.12, 1.12, 38, 5,
                POINTS, 0x211A18, 0xA2582A, 0x100C0B, DARK_EYE, false, 0.05, "classic",
                talents(BEWACHEN, 3, KAMPF, 2), "Schnell, wachsam und elegant."));
        add(new Breed("mops", "Mops", GEWOEHNLICH, 0.56, 0.9, 24, 2,
                DARK_MASK, 0xD9BC8D, 0xE6CFA6, 0x1E1A18, DARK_EYE, true, 0.1, "grumpy",
                talents(KUNSTSTUECKE, 2), "Schnarcht laut, liebt lauter."));
        add(new Breed("chihuahua", "Chihuahua", GEWOEHNLICH, 0.46, 1.05, 20, 2,
                SOLID, 0xD6A56A, 0xEED5AE, 0xA8763E, DARK_EYE, false, 0.1, "puppy",
                talents(SPUERNASE, 2, BEI_FUSS, 2), "Winzig klein, riesiges Ego."));
        add(new Breed("windhund", "Windhund", EPISCH, 1.06, 1.35, 30, 4,
                SOLID, 0x8E9097, 0xC9CACE, 0x6A6B70, DARK_EYE, false, 0.0, "classic",
                talents(BEI_FUSS, 3), "Der schnellste Hund auf dem Server."));
        add(new Breed("shiba", "Shiba Inu", SELTEN, 0.76, 1.08, 30, 3,
                URAJIRO, 0xCB712D, 0xF4E4C8, 0x8E4C1C, DARK_EYE, false, 0.35, "cute",
                talents(ROBUSTHEIT, 2, SPUERNASE, 2), "Much wow. Very Hund."));
        add(new Breed("corgi", "Corgi", SELTEN, 0.62, 1.0, 28, 3,
                BICOLOR, 0xCC7A32, 0xF8F3EA, 0x9A5822, BROWN_EYE, false, 0.35, "cute",
                talents(GEHORSAM, 2, KUNSTSTUECKE, 2), "Kurze Beine, königliche Haltung."));
        add(new Breed("bulldogge", "Französische Bulldogge", GEWOEHNLICH, 0.62, 0.92, 30, 3,
                BRINDLE, 0x4A3B31, 0x7A6252, 0x241B16, DARK_EYE, false, 0.05, "grumpy",
                talents(ROBUSTHEIT, 2), "Fledermausohren und viel Charme."));
        add(new Breed("dogge", "Deutsche Dogge", EPISCH, 1.52, 1.05, 48, 6,
                PATCHES, 0xF4F4F4, 0xFFFFFF, 0x1C1C1E, BROWN_EYE, true, 0.05, "big",
                talents(KAMPF, 2, ROBUSTHEIT, 2), "Der Apollo unter den Hunden."));
        add(new Breed("berner", "Berner Sennenhund", EPISCH, 1.26, 0.95, 46, 5,
                TRICOLOR, 0x9A5226, 0xF5F2EC, 0x16141A, BROWN_EYE, false, 0.6, "big",
                talents(ROBUSTHEIT, 3, BEWACHEN, 2), "Flauschiger Bergbegleiter."));
        add(new Breed("jackrussell", "Jack Russell Terrier", GEWOEHNLICH, 0.56, 1.12, 24, 3,
                PATCHES, 0xF6F3EE, 0xFFFFFF, 0xB0702F, BROWN_EYE, true, 0.15, "puppy",
                talents(APPORTIEREN, 2, BEI_FUSS, 2, KUNSTSTUECKE, 2), "Energie für drei Hunde."));
        add(new Breed("samojede", "Samojede", EPISCH, 1.0, 1.0, 36, 4,
                SOLID, 0xF7F7F3, 0xFFFFFF, 0xE3E3DC, DARK_EYE, false, 0.95, "cute",
                talents(ROBUSTHEIT, 2, KUNSTSTUECKE, 2), "Eine lächelnde Wolke."));
        add(new Breed("boxer", "Boxer", GEWOEHNLICH, 1.02, 1.05, 36, 5,
                DARK_MASK, 0xC27B3B, 0xF4EEE6, 0x1F1A17, BROWN_EYE, false, 0.05, "classic",
                talents(KAMPF, 2, KUNSTSTUECKE, 2), "Verspielter Clown mit Kämpferherz."));
        add(new Breed("akita", "Akita Inu", EPISCH, 1.2, 1.02, 44, 5,
                BRINDLE, 0x2C2E33, 0xF3F3F0, 0xA3A7AE, DARK_EYE, false, 0.6, "classic",
                talents(BEWACHEN, 3, ROBUSTHEIT, 2, GEHORSAM, 2), "Stolzer Wächter aus Japan, treu bis zum Ende."));
        add(new Breed("sheltie", "Sheltie", SELTEN, 0.66, 1.08, 26, 3,
                BICOLOR, 0xC5853A, 0xF7F3EA, 0x7A4A1C, BROWN_EYE, false, 0.85, "cute",
                talents(GEHORSAM, 3, KUNSTSTUECKE, 2, BEI_FUSS, 2), "Kleiner Hütehund mit großer Mähne."));
        add(new Breed("aussie", "Australian Shepherd", EPISCH, 0.98, 1.12, 34, 4,
                MERLE, 0x8F98A6, 0xF5F4F0, 0x1E1F25, BLUE_EYE, false, 0.6, "classic",
                talents(KUNSTSTUECKE, 3, APPORTIEREN, 2, BEI_FUSS, 2, ELIXIERE, 2), "Arbeitstier mit Blue-Merle-Fell und hellen Augen."));
        add(new Breed("hollaender", "Holländischer Schäferhund", SELTEN, 1.1, 1.1, 40, 5,
                BRINDLE, 0xB5843F, 0xCDA866, 0x2A2016, DARK_EYE, false, 0.25, "classic",
                talents(BEWACHEN, 3, KAMPF, 2, AURA, 2), "Gestromter Allrounder, mutig und arbeitsfreudig."));
        add(new Breed("leonberger", "Leonberger", EPISCH, 1.42, 0.95, 50, 5,
                DARK_MASK, 0xC48A3E, 0xDDB373, 0x1E1915, BROWN_EYE, true, 0.85, "big",
                talents(ROBUSTHEIT, 3, BEWACHEN, 2, KUNSTSTUECKE, 2), "Sanfter Löwe mit gewaltiger Mähne."));
        add(new Breed("malinois", "Malinois", EPISCH, 1.06, 1.2, 38, 6,
                DARK_MASK, 0xC48A4A, 0xDCA868, 0x1A1511, BROWN_EYE, true, 0.08, "classic",
                talents(KAMPF, 3, BEWACHEN, 3, GEHORSAM, 2), "Belgischer Diensthund, blitzschnell und unermüdlich."));
        add(new Breed("kangal", "Kangal", EPISCH, 1.45, 1.0, 54, 7,
                DARK_MASK, 0xD8C096, 0xE9DABB, 0x1C1917, BROWN_EYE, true, 0.25, "big",
                talents(BEWACHEN, 3, ROBUSTHEIT, 3, AURA, 2), "Anatolischer Herdenschutzhund, selbst Wölfe weichen ihm aus."));
        add(new Breed("greyhound", "Greyhound", EPISCH, 1.08, 1.32, 30, 4,
                BICOLOR, 0x2B2A2E, 0xF2F0EC, 0x18181A, DARK_EYE, false, 0.0, "classic",
                talents(APPORTIEREN, 3, BEI_FUSS, 2), "Sprinter von der Rennbahn, schlank und blitzschnell."));
        add(new Breed("mischling", "Mischling", GEWOEHNLICH, 0.92, 1.0, 32, 4,
                PATCHES, 0xB08758, 0xEDE3D2, 0x5A3B24, AMBER_EYE, true, 0.35, "classic",
                talents(GEHORSAM, 2, ROBUSTHEIT, 2), "Ein bisschen von allem, ganz viel Herz."));
    }

    private Breeds() {
    }

    private static void add(Breed breed) {
        BY_ID.put(breed.id(), breed);
    }

    public static List<Breed> all() {
        return List.copyOf(BY_ID.values());
    }

    public static Breed byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static Breed random() {
        List<Breed> list = all();
        return list.get(ThreadLocalRandom.current().nextInt(list.size()));
    }

    public static Map<String, Breed> map() {
        return Collections.unmodifiableMap(BY_ID);
    }
}
