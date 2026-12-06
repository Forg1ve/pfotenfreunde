package de.pfotenfreunde.breed;

import java.util.EnumMap;
import java.util.Map;

/**
 * Eine Hunderasse.
 *
 * @param id          technischer Name (Texturen, Wolfsvariante)
 * @param name        Anzeigename
 * @param tier        Seltenheit (bestimmt den Adoptionspreis)
 * @param scale       Größe (1.0 = normaler Wolf)
 * @param speed       Faktor auf die Laufgeschwindigkeit
 * @param health      Basis-Lebenspunkte
 * @param damage      Basis-Angriffsschaden
 * @param pattern     Fellmuster
 * @param base        Grundfarbe (RGB)
 * @param second      Zweitfarbe (meist hell: Bauch, Brust, Abzeichen)
 * @param third       Drittfarbe (meist dunkel: Sattel, Maske, Punkte)
 * @param eye         Augenfarbe
 * @param earsDark    Ohren in der Drittfarbe
 * @param fluff       Stärke der Fell-Struktur (0..1)
 * @param sound       Wolf-Soundvariante (classic, puppy, big, cute, grumpy, sad, angry)
 * @param talents     Talent je Fähigkeit (1 = normal, 2 = begabt, 3 = Naturtalent)
 * @param lore        Kurzbeschreibung
 */
public record Breed(String id, String name, Tier tier, double scale, double speed, double health, double damage,
                    Pattern pattern, int base, int second, int third, int eye, boolean earsDark, double fluff,
                    String sound, Map<Skill, Integer> talents, String lore) {

    public enum Tier {
        GEWOEHNLICH("Gewöhnlich", "#B8C4CC", 4),
        SELTEN("Selten", "#6EC1FF", 10),
        EPISCH("Episch", "#D58CFF", 18);

        public final String displayName;
        public final String color;
        public final int defaultCost;

        Tier(String displayName, String color, int defaultCost) {
            this.displayName = displayName;
            this.color = color;
            this.defaultCost = defaultCost;
        }
    }

    public int talent(Skill skill) {
        return talents.getOrDefault(skill, 1);
    }

    /** XP-Faktor durch Talent. */
    public double talentMultiplier(Skill skill) {
        return switch (talent(skill)) {
            case 3 -> 1.8;
            case 2 -> 1.35;
            default -> 1.0;
        };
    }

    /** Hex-Farbe für Texte (Grundfarbe, aufgehellt wenn zu dunkel). */
    public String textColor() {
        int c = base;
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        double lum = 0.299 * r + 0.587 * g + 0.114 * b;
        if (lum < 90) {
            c = second;
            r = (c >> 16) & 255; g = (c >> 8) & 255; b = c & 255;
            if (0.299 * r + 0.587 * g + 0.114 * b < 90) { r = 200; g = 200; b = 210; }
        }
        return String.format("#%02X%02X%02X", r, g, b);
    }

    static Map<Skill, Integer> talents(Object... pairs) {
        Map<Skill, Integer> map = new EnumMap<>(Skill.class);
        for (int i = 0; i < pairs.length; i += 2) map.put((Skill) pairs[i], (Integer) pairs[i + 1]);
        return map;
    }
}
