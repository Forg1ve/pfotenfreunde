package de.pfotenfreunde.texgen;

import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.pfotenfreunde.breed.Breeds;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Malt die Texturen für die Blender-Hundemodelle (assets/pfotenfreunde/dogmodels/*.json).
 * Gleiche Fellmuster wie der Textur-Generator des Paper-Plugins, aber für die Würfel-Listen der eigenen Modelle.
 * Aufruf: gradlew genModelTextures
 */
public final class ModelTextures {

    public enum Mood { TAME, WILD, ANGRY }

    enum Region { CROWN, FACE, CHEEK, HEAD_BACK, CHIN, MUZZLE_TOP, NOSE_FRONT, MUZZLE_SIDE, JAW, EAR, SPINE, SIDE, BELLY, CHEST, REAR, LEG, PAW, TAIL, NOSE }

    enum Kind { HEAD, SNOUT, JAW, EAR, BODY_ROT, BODY, NECK, LEG, UPPER_LEG, PAW, TAIL, COLLAR, BRISKET, THROAT, BROW, NOSE }

    enum Face { TOP, BOTTOM, RIGHT, FRONT, LEFT, BACK }

    /** Ein Punkt auf der Oberfläche des Modells. */
    static final class Pt {
        Region region;
        Face face;
        double fx, fy;      // 0..1 auf der Fläche
        int px, py, fw, fh; // Pixel auf der Fläche
        double up = 0.5;    // 0 = Bauch/unten, 1 = Rücken/oben
        double len = 0.5;   // 0 = vorne (Hals), 1 = hinten
        double front;       // Kopfseiten: 1 = Richtung Gesicht
        boolean frontLeg;
        boolean baby;
        int tx, ty;         // Texturkoordinate (Modellpixel)
        boolean mane;
        int qx, qy, qw, qh; // Texel auf der Fläche (S-fache Dichte) und Flächengröße in Texeln
        int gx, gy;         // Texel im Bild
        double ux, uy;      // Texturkoordinate in Modellpixeln, stufenlos (für Muster ohne Treppen)
        double dirx, diry = 1; // Wuchsrichtung des Fells im Texturraum
        boolean brow, innerEar;
    }

    record Box(Kind kind, int u, int v, int w, int h, int d, double lenFrom, double lenTo, boolean frontLeg, boolean mane,
               boolean inner, float ox) {
        static Box of(Kind kind, int u, int v, int w, int h, int d) {
            return new Box(kind, u, v, w, h, d, 0, 1, false, false, false, 0);
        }
    }

    /**
     * Texel je Modellpixel. Doppelte Dichte reicht für Lichtpunkt im Auge, nassen Nasenspiegel, Zehen und Fellstriche,
     * bleibt aber klar pixelig (kein Fotolook). Die UVs im Modell bleiben in Modellpixeln.
     */
    static final int S = 2;

    /** Augenzeile / Abstand vom Rand für den aktuell gemalten Kopf. */
    private static int eyeRow = 2, eyeInset = 0;
    /** Kopfwürfel des aktuellen Modells (x-Ursprung, Breite, Höhe) – für die Augenbrauen-Würfel. */
    private static float headOx;
    private static int headW = 6, headH = 5;
    /** Hat das Modell einen eigenen Unterkiefer (Lefzenlinie unten an der Oberschnauze)? */
    private static boolean hasJaw;

    private ModelTextures() {
    }

    public static void main(String[] args) throws Exception {
        Path assets = Path.of(args.length > 0 ? args[0] : "src/main/resources/assets/pfotenfreunde");
        Path out = assets.resolve("textures/entity/dogmodel");
        Files.createDirectories(out);
        int n = 0;
        try (var files = Files.list(assets.resolve("dogmodels"))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                JsonObject o;
                try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
                    o = JsonParser.parseReader(r).getAsJsonObject();
                }
                String id = o.get("breed").getAsString();
                Breed breed = Breeds.byId(id);
                if (breed == null) {
                    System.out.println("unbekannte Rasse: " + id);
                    continue;
                }
                List<Box> boxes = new ArrayList<>();
                int[] head = null, snout = null;
                hasJaw = false;
                for (JsonElement be : o.getAsJsonArray("bones")) {
                    for (JsonElement ce : be.getAsJsonObject().getAsJsonArray("cubes")) {
                        JsonObject c = ce.getAsJsonObject();
                        Kind kind = Kind.valueOf(c.get("kind").getAsString());
                        if (kind == Kind.COLLAR) continue; // Halsband hat eine eigene, weiße Textur (collar.png)
                        JsonArray size = c.getAsJsonArray("size"), uv = c.getAsJsonArray("uv"), org = c.getAsJsonArray("origin");
                        JsonArray len = c.has("len") ? c.getAsJsonArray("len") : null;
                        boxes.add(new Box(kind, uv.get(0).getAsInt(), uv.get(1).getAsInt(),
                                size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt(),
                                len == null ? 0 : len.get(0).getAsDouble(), len == null ? 1 : len.get(1).getAsDouble(),
                                c.has("frontLeg") && c.get("frontLeg").getAsBoolean(), c.has("mane") && c.get("mane").getAsBoolean(),
                                c.has("inner") && c.get("inner").getAsBoolean(), org.get(0).getAsFloat()));
                        int y0 = Math.round(org.get(1).getAsFloat());
                        if (kind == Kind.JAW) hasJaw = true;
                        if (kind == Kind.HEAD && head == null) {
                            head = new int[]{y0, size.get(0).getAsInt()};
                            headOx = org.get(0).getAsFloat();
                            headW = size.get(0).getAsInt();
                            headH = size.get(1).getAsInt();
                        }
                        if (kind == Kind.SNOUT && snout == null) snout = new int[]{y0};
                    }
                }
                // Augen direkt über der Schnauze, bei breiten Köpfen etwas nach innen
                eyeRow = head != null && snout != null ? Math.max(1, snout[0] - head[0] - 1) : 2;
                eyeInset = head != null && head[1] >= 8 ? 1 : 0;
                JsonArray tex = o.getAsJsonArray("texture");
                for (Mood mood : Mood.values()) {
                    BufferedImage img = paint(breed, mood, boxes.toArray(Box[]::new), tex.get(0).getAsInt(), tex.get(1).getAsInt(), false);
                    ImageIO.write(img, "png", out.resolve(id + "_" + mood.name().toLowerCase(Locale.ROOT) + ".png").toFile());
                }
                n++;
            }
        }
        // Halsband: weiß mit leichter Struktur, wird beim Zeichnen mit der Halsbandfarbe eingefärbt
        BufferedImage collar = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 64; y++)
            for (int x = 0; x < 64; x++)
                collar.setRGB(x, y, 0xFF000000 | shade(0xF6F6F6, 0.93 + 0.07 * hash(x, y, 11)));
        ImageIO.write(collar, "png", out.resolve("collar.png").toFile());
        System.out.println(n + " Rassen gemalt -> " + out);
    }

    private static BufferedImage paint(Breed breed, Mood mood, Box[] boxes, int width, int height, boolean baby) {
        BufferedImage img = new BufferedImage(width * S, height * S, BufferedImage.TYPE_INT_ARGB);
        int seed = breed.id().hashCode();
        for (Box box : boxes) {
            for (Face face : Face.values()) {
                int[] r = rect(box, face);
                int fw = r[2], fh = r[3];
                for (int qy = 0; qy < fh * S; qy++) {
                    for (int qx = 0; qx < fw * S; qx++) {
                        Pt p = new Pt();
                        p.face = face;
                        p.qx = qx;
                        p.qy = qy;
                        p.qw = fw * S;
                        p.qh = fh * S;
                        p.px = qx / S;
                        p.py = qy / S;
                        p.fw = fw;
                        p.fh = fh;
                        // 0..1 über die Fläche; in der Pixelmitte genau wie bei einfacher Dichte
                        p.fx = fw <= 1 ? 0.5 : clamp01(((qx + 0.5) / S - 0.5) / (fw - 1));
                        p.fy = fh <= 1 ? 0.5 : clamp01(((qy + 0.5) / S - 0.5) / (fh - 1));
                        p.gx = r[0] * S + qx;
                        p.gy = r[1] * S + qy;
                        p.tx = r[0] + p.px;
                        p.ty = r[1] + p.py;
                        p.ux = (p.gx + 0.5) / S - 0.5;
                        p.uy = (p.gy + 0.5) / S - 0.5;
                        p.baby = baby;
                        p.frontLeg = box.frontLeg();
                        p.mane = box.mane();
                        classify(box, p);
                        int rgb = color(breed, p, seed);
                        rgb = fur(breed, p, rgb, seed);
                        rgb = details(breed, mood, box, p, rgb);
                        if (p.gx < width * S && p.gy < height * S) img.setRGB(p.gx, p.gy, 0xFF000000 | rgb);
                    }
                }
            }
        }
        return img;
    }

    private static double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }

    /** Wuchsrichtung des Fells auf der Fläche (Texturraum, y nach unten). */
    private static void dir(Pt p, double dx, double dy) {
        double l = Math.hypot(dx, dy);
        p.dirx = dx / l;
        p.diry = dy / l;
    }

    /** x, y, Breite, Höhe einer Fläche im Textur-Netz. */
    static int[] rect(Box b, Face f) {
        int u = b.u(), v = b.v(), w = b.w(), h = b.h(), d = b.d();
        return switch (f) {
            case TOP -> new int[]{u + d, v, w, d};
            case BOTTOM -> new int[]{u + d + w, v, w, d};
            case RIGHT -> new int[]{u, v + d, d, h};
            case FRONT -> new int[]{u + d, v + d, w, h};
            case LEFT -> new int[]{u + d + w, v + d, d, h};
            case BACK -> new int[]{u + 2 * d + w, v + d, w, h};
        };
    }

    private static double lenMap(Box b, double t) {
        return b.lenFrom() + (b.lenTo() - b.lenFrom()) * t;
    }

    private static void classify(Box b, Pt p) {
        switch (b.kind()) {
            case HEAD -> {
                switch (p.face) {
                    case FRONT -> { p.region = Region.FACE; dir(p, (p.fx - 0.5) * 0.8, -1); }
                    case TOP -> { p.region = Region.CROWN; p.up = 1; dir(p, 0, -1); }
                    case BOTTOM -> { p.region = Region.CHIN; p.up = 0; dir(p, 0, -1); }
                    case BACK -> { p.region = Region.HEAD_BACK; dir(p, 0, 1); }
                    case RIGHT -> { p.region = Region.CHEEK; p.front = p.fx; p.up = 1 - p.fy; dir(p, -1, 0.25); }
                    case LEFT -> { p.region = Region.CHEEK; p.front = 1 - p.fx; p.up = 1 - p.fy; dir(p, 1, 0.25); }
                }
                p.len = 0;
            }
            case SNOUT -> {
                switch (p.face) {
                    case FRONT -> { p.region = Region.NOSE_FRONT; dir(p, 0, 1); }
                    case TOP -> { p.region = Region.MUZZLE_TOP; p.up = 1; dir(p, 0, -1); }
                    case BOTTOM -> { p.region = Region.JAW; p.up = 0; dir(p, 0, -1); }
                    case RIGHT -> { p.region = Region.MUZZLE_SIDE; p.up = 1 - p.fy; p.front = p.fx; dir(p, -1, 0.3); }
                    case LEFT -> { p.region = Region.MUZZLE_SIDE; p.up = 1 - p.fy; p.front = 1 - p.fx; dir(p, 1, 0.3); }
                    default -> { p.region = Region.MUZZLE_SIDE; p.up = 1 - p.fy; dir(p, 0, 1); }
                }
                p.len = 0;
            }
            case JAW -> {
                p.region = Region.JAW;
                p.up = 0;
                p.len = 0;
                dir(p, p.face == Face.RIGHT ? -1 : p.face == Face.LEFT ? 1 : 0, 0.4);
            }
            case NOSE -> {
                p.region = Region.NOSE;
                p.len = 0;
            }
            case BROW -> {
                // Augenbrauenwulst: gleiche Farbe wie das Gesicht direkt über dem Auge
                p.region = Region.FACE;
                p.brow = true;
                p.fw = headW;
                p.fh = headH;
                p.px = Math.max(0, Math.min(headW - 1, (int) Math.floor(b.ox() - headOx + 0.01) + (b.w() > 1 && p.fx > 0.5 ? 1 : 0)));
                p.py = Math.max(0, eyeRow - 1);
                p.fx = headW <= 1 ? 0.5 : p.px / (double) (headW - 1);
                p.fy = headH <= 1 ? 0.5 : p.py / (double) (headH - 1);
                p.len = 0;
                dir(p, 0, -1);
            }
            case NECK -> {
                // Hals (Würfel zeigt nach oben, +z = Nacken): Kehle vorn wie die Brust, Nacken wie der Rücken
                switch (p.face) {
                    case FRONT, BOTTOM -> { p.region = Region.CHEST; p.up = 0.45 + 0.3 * (1 - p.fy); }
                    case BACK, TOP -> { p.region = Region.SPINE; p.up = 1; }
                    case RIGHT -> { p.region = Region.SIDE; p.up = 0.3 + 0.7 * (1 - p.fx); }
                    case LEFT -> { p.region = Region.SIDE; p.up = 0.3 + 0.7 * p.fx; }
                }
                p.len = 0.02;
                p.mane = true;
                dir(p, 0, 1);
            }
            case THROAT -> {
                // Kehle: unten vorn am Hals, geht in die Vorbrust über
                switch (p.face) {
                    case RIGHT, LEFT -> { p.region = Region.SIDE; p.up = 0.35; }
                    default -> { p.region = Region.CHEST; p.up = 0.45 + 0.3 * (1 - p.fy); }
                }
                p.len = 0.02;
                p.mane = true;
                dir(p, 0, 1);
            }
            case BRISKET -> {
                // Vorbrust: Brustbein vorn zwischen den Schultern
                switch (p.face) {
                    case RIGHT, LEFT -> { p.region = Region.SIDE; p.up = 0.3 + 0.45 * (1 - p.fy); }
                    case TOP -> { p.region = Region.CHEST; p.up = 0.85; }
                    case BOTTOM -> { p.region = Region.CHEST; p.up = 0.3; }
                    default -> { p.region = Region.CHEST; p.up = 0.35 + 0.5 * (1 - p.fy); }
                }
                p.len = 0.02;
                p.mane = true;
                dir(p, 0, 1);
            }
            case UPPER_LEG -> {
                // Oberarm/Oberschenkel: wie das Bein, aber nur der obere Teil (keine Pfotenfarbe)
                p.region = Region.LEG;
                p.fy = p.face == Face.TOP ? 0 : p.face == Face.BOTTOM ? 0.4 : p.fy * 0.4;
                p.up = 0.2;
                dir(p, 0, 1);
            }
            case PAW -> {
                p.region = Region.PAW;
                p.fy = 1;
                p.up = 0;
                dir(p, 0, 1);
            }
            case EAR -> {
                p.region = Region.EAR;
                p.innerEar = b.inner() && p.face == Face.FRONT;
                dir(p, 0, 1);
            }
            case BODY_ROT -> {
                switch (p.face) {
                    case BACK -> { p.region = Region.SPINE; p.up = 1; p.len = lenMap(b, p.fy); }
                    case FRONT -> { p.region = Region.BELLY; p.up = 0; p.len = lenMap(b, p.fy); }
                    case RIGHT -> { p.region = Region.SIDE; p.up = 1 - p.fx; p.len = lenMap(b, p.fy); }
                    case LEFT -> { p.region = Region.SIDE; p.up = p.fx; p.len = lenMap(b, p.fy); }
                    case TOP -> { p.region = Region.CHEST; p.up = 1 - p.fy; p.len = b.lenFrom(); }
                    case BOTTOM -> { p.region = Region.REAR; p.up = 1 - p.fy; p.len = b.lenTo(); }
                }
                dir(p, 0, 1);
            }
            case BODY -> {
                switch (p.face) {
                    case TOP -> { p.region = Region.SPINE; p.up = 1; p.len = lenMap(b, 1 - p.fy); dir(p, 0, -1); }
                    case BOTTOM -> { p.region = Region.BELLY; p.up = 0; p.len = lenMap(b, 1 - p.fy); dir(p, 0, -1); }
                    case FRONT -> { p.region = b.lenFrom() < 0.05 ? Region.CHEST : Region.SIDE; p.up = 1 - p.fy; p.len = b.lenFrom(); dir(p, 0, 1); }
                    case BACK -> { p.region = b.lenTo() > 0.95 ? Region.REAR : Region.SIDE; p.up = 1 - p.fy; p.len = b.lenTo(); dir(p, 0, 1); }
                    case RIGHT -> { p.region = Region.SIDE; p.up = 1 - p.fy; p.len = lenMap(b, 1 - p.fx); dir(p, -1, 0.55); }
                    case LEFT -> { p.region = Region.SIDE; p.up = 1 - p.fy; p.len = lenMap(b, p.fx); dir(p, 1, 0.55); }
                }
            }
            case LEG -> {
                if (p.face == Face.TOP) p.fy = 0;
                p.fy = lenMap(b, p.fy); // geteiltes Hinterbein (Sprunggelenk): Abschnitt auf die ganze Beinlänge
                if (p.face == Face.BOTTOM) p.region = Region.PAW;
                else p.region = p.fy > 0.8 ? Region.PAW : Region.LEG;
                p.up = 0;
                dir(p, 0, 1);
            }
            case TAIL -> {
                p.region = Region.TAIL;
                if (b.d() >= b.h()) {
                    // Schwanz liegt entlang z: fy = 0 an der Wurzel, 1 an der Spitze
                    switch (p.face) {
                        case RIGHT -> { p.fy = 1 - p.fx; dir(p, -1, 0.15); }
                        case LEFT -> { p.fy = p.fx; dir(p, 1, 0.15); }
                        case TOP, BOTTOM -> { p.fy = 1 - p.fy; dir(p, 0, -1); }
                        case FRONT -> { p.fy = 0; dir(p, 0, 1); }
                        case BACK -> { p.fy = 1; dir(p, 0, 1); }
                    }
                } else {
                    if (p.face == Face.TOP) p.fy = 0;
                    if (p.face == Face.BOTTOM) p.fy = 1;
                    dir(p, 0, 1);
                }
                p.len = 1;
                p.up = 1;
            }
            case COLLAR -> p.region = null;
        }
    }

    // ------------------------------------------------------------------ Muster

    private static int color(Breed b, Pt p, int seed) {
        if (p.region == null) return shade(0xF4F4F4, p.face == Face.TOP ? 1.0 : p.face == Face.BOTTOM ? 0.8 : 0.9 + 0.06 * (hash(p.gx, p.gy, 3) - 0.5));
        if (p.region == Region.NOSE) return 0x1B1616;
        int base = b.base(), light = b.second(), dark = b.third();
        int c = switch (b.pattern()) {
            case SOLID -> solid(b, p);
            case BICOLOR -> bicolor(b, p);
            case SADDLE -> saddle(b, p);
            case TRICOLOR -> tricolor(b, p);
            case MASK -> mask(b, p);
            case POINTS -> points(b, p);
            case SPOTS -> spots(b, p, seed);
            case PATCHES -> patches(b, p, seed);
            case DARK_MASK -> darkMask(b, p);
            case BRINDLE -> brindle(b, p, seed);
            case URAJIRO -> urajiro(b, p);
            case MERLE -> merle(b, p, seed);
        };
        // Ohren
        if (p.region == Region.EAR) {
            if (b.earsDark()) c = dark;
            else if (b.pattern() != Pattern.SPOTS && b.pattern() != Pattern.MASK && b.pattern() != Pattern.TRICOLOR) c = shade(c, 0.9);
        }
        return c;
    }

    /**
     * Fell: Haarsträhnen in Wuchsrichtung (gestrecktes Rauschen), Unterwolle in den Lücken (Doppelfell), helle Haarspitzen,
     * feine Körnung und die Grundschattierung (unten dunkler, Bauch und Kinn im Schatten).
     */
    private static int fur(Breed b, Pt p, int c, int seed) {
        if (p.region == null || p.region == Region.NOSE) return c;
        double coat = Math.max(0.12, Math.min(1, b.fluff()));
        double along = p.gx * p.dirx + p.gy * p.diry;
        double across = -p.gx * p.diry + p.gy * p.dirx;
        double strand = valueNoise(along / (1.4 + 2.6 * coat), across / 0.9, seed + 101);
        double fine = hash(p.gx, p.gy, seed) - 0.5;
        double f = 1 + strand * (0.06 + 0.11 * coat) + fine * (0.05 + 0.03 * coat);
        if (p.region == Region.SIDE || p.region == Region.LEG || p.region == Region.CHEEK || p.region == Region.MUZZLE_SIDE) {
            f *= 0.9 + 0.1 * p.up;
        }
        if (p.region == Region.LEG) f *= 1 - 0.06 * p.fy;
        if (p.region == Region.BELLY || p.region == Region.CHIN || p.region == Region.JAW) f *= 0.94;
        if (p.region == Region.SPINE) f *= 0.97;
        int col = shade(c, f);
        // Unterwolle scheint zwischen den Strähnen durch (heller, gräulich)
        if (coat > 0.3 && strand < -0.3) col = mix(col, undercoat(c), Math.min(0.45, (-strand - 0.3) * coat * 1.6));
        // helle Haarspitzen auf den Strähnen
        if (strand > 0.55 && fine > 0.25) col = mix(col, 0xFFFFFF, 0.06 + 0.06 * coat);
        return col;
    }

    private static int undercoat(int c) {
        double l = luminance(c);
        int under = l < 90 ? 0x6E655E : l < 170 ? 0xCDBDA6 : 0xF0EAE0;
        return mix(c, under, 0.55);
    }

    private static boolean isHead(Region r) {
        return r == Region.FACE || r == Region.CROWN || r == Region.CHEEK || r == Region.HEAD_BACK || r == Region.CHIN;
    }

    private static boolean isMuzzle(Region r) {
        return r == Region.MUZZLE_TOP || r == Region.NOSE_FRONT || r == Region.MUZZLE_SIDE || r == Region.JAW;
    }

    private static boolean underside(Pt p) {
        return p.region == Region.BELLY || p.region == Region.CHIN || p.region == Region.JAW
                || (p.region == Region.SIDE && p.up < 0.25) || (p.region == Region.CHEST && p.up < 0.55);
    }

    private static int solid(Breed b, Pt p) {
        if (underside(p)) return mix(b.base(), b.second(), 0.65);
        if (p.region == Region.SIDE && p.up < 0.45) return mix(b.base(), b.second(), 0.3);
        if (p.region == Region.SPINE) return mix(b.base(), b.third(), 0.25);
        if (p.region == Region.NOSE_FRONT || p.region == Region.MUZZLE_SIDE && p.up < 0.5) return mix(b.base(), b.second(), 0.4);
        return b.base();
    }

    /** Weiße Blesse in der Gesichtsmitte. */
    private static boolean blaze(Pt p) {
        if (p.region == Region.FACE) return p.fx > 0.3 && p.fx < 0.7 && (p.fy < 0.35 || p.fy > 0.55);
        if (p.region == Region.CROWN) return p.fx > 0.3 && p.fx < 0.7 && p.fy > 0.4;
        return false;
    }

    private static int bicolor(Breed b, Pt p) {
        int base = b.base(), white = b.second();
        if (underside(p) || p.region == Region.PAW || blaze(p)) return white;
        if (isMuzzle(p.region)) return (p.region == Region.MUZZLE_SIDE && p.up > 0.6) ? base : white;
        if (p.region == Region.CHEST) return white;
        if (p.region == Region.LEG && p.fy > (p.frontLeg ? 0.35 : 0.6)) return white;
        if (p.region == Region.TAIL && p.fy > 0.72) return white;
        if (p.region == Region.FACE && p.fy > 0.7) return white;
        // Kragen (Border Collie) bzw. weiße Brust (Corgi)
        if (p.mane && (p.region == Region.SIDE && p.up < 0.55 || p.region == Region.BELLY)) return white;
        if (p.baby && p.region == Region.SIDE && p.len < 0.25 && p.up < 0.7) return white;
        return base;
    }

    private static int saddle(Breed b, Pt p) {
        int tan = b.base(), black = b.third();
        if (p.region == Region.SPINE && p.len > 0.15) return black;
        if (p.region == Region.SIDE && p.len > 0.2 && p.up > 0.45) return mix(black, tan, p.up < 0.55 ? 0.35 : 0.0);
        if (p.mane && p.region == Region.SIDE && p.up > 0.75) return black;
        if (p.region == Region.TAIL) return p.fy > 0.6 ? black : mix(tan, black, 0.6);
        if (isMuzzle(p.region)) return p.region == Region.JAW ? mix(tan, black, 0.4) : mix(tan, black, 0.8);
        if (p.region == Region.FACE) return p.fy > 0.55 ? mix(tan, black, 0.7) : p.fx > 0.3 && p.fx < 0.7 && p.fy < 0.45 ? mix(tan, black, 0.55) : tan;
        if (p.region == Region.CROWN) return mix(tan, black, 0.45);
        if (p.region == Region.CHEEK) return p.front > 0.6 && p.up < 0.5 ? mix(tan, black, 0.5) : tan;
        if (underside(p)) return mix(tan, b.second(), 0.6);
        if (p.region == Region.LEG || p.region == Region.PAW) return mix(tan, b.second(), 0.25);
        return tan;
    }

    private static int tricolor(Breed b, Pt p) {
        int tan = b.base(), white = b.second(), black = b.third();
        boolean berner = b.id().equals("berner");
        if (p.region == Region.SPINE && p.len > (berner ? -1 : 0.2)) return black;
        if (p.region == Region.SIDE && p.up > (berner ? 0.35 : 0.42) && p.len > (berner ? -1 : 0.2)) return black;
        if (p.region == Region.TAIL) return p.fy > 0.75 ? white : black;
        if (underside(p) || p.region == Region.PAW || blaze(p)) return white;
        if (isMuzzle(p.region)) return white;
        if (p.region == Region.CHEST) return white;
        if (berner) {
            if (p.region == Region.FACE) {
                if (p.py == 1 && (p.px == 1 || p.px == p.fw - 2)) return tan; // Augenbrauen
                return p.fy > 0.6 ? tan : black;
            }
            if (p.region == Region.CHEEK) return p.up < 0.45 ? tan : black;
            if (p.region == Region.CROWN || p.region == Region.HEAD_BACK || p.region == Region.EAR) return black;
            if (p.region == Region.LEG) return p.fy > 0.55 ? (p.fy > 0.75 ? white : tan) : black;
            if (p.region == Region.SIDE) return tan;
            return black;
        }
        if (p.region == Region.LEG && p.fy > 0.5) return white;
        return tan;
    }

    private static int mask(Breed b, Pt p) {
        int grey = b.base(), white = b.second(), dark = b.third();
        switch (p.region) {
            case FACE -> {
                if (p.fy < 0.4 && p.fx > 0.34 && p.fx < 0.66) return dark;      // Mittelstreifen
                if (p.py == 1 && (p.px == 0 || p.px == p.fw - 1)) return white; // "Augenbrauen"
                if (p.fy < 0.3) return grey;
                return white;
            }
            case CROWN, HEAD_BACK, EAR -> { return dark; }
            case CHEEK -> { return p.up < 0.55 || p.front > 0.7 ? white : grey; }
            case SPINE -> { return dark; }
            case SIDE -> { return p.up > 0.62 ? dark : p.up > 0.32 ? grey : white; }
            case TAIL -> { return p.fy > 0.78 ? white : (p.face == Face.FRONT ? white : dark); }
            case LEG, PAW -> { return p.fy < 0.25 && !p.frontLeg ? grey : white; }
            default -> { return white; }
        }
    }

    private static int points(Breed b, Pt p) {
        int black = b.base(), tan = b.second();
        switch (p.region) {
            case FACE -> {
                if (p.py == 1 && (p.px == 0 || p.px == p.fw - 1)) return tan;  // Punkte über den Augen
                if (p.fy > 0.7 && (p.fx < 0.25 || p.fx > 0.75)) return tan;
                return black;
            }
            case CHEEK -> { return p.up < 0.4 && p.front > 0.4 ? tan : black; }
            case MUZZLE_SIDE, JAW, CHIN -> { return tan; }
            case NOSE_FRONT -> { return p.py == 0 ? black : tan; }
            case MUZZLE_TOP -> { return p.fy > 0.6 ? tan : black; }
            case CHEST -> { return (p.fx < 0.45 || p.fx > 0.55) && p.up < 0.6 ? tan : black; }
            case LEG -> { return p.fy > (p.frontLeg ? 0.45 : 0.55) ? tan : black; }
            case PAW -> { return tan; }
            case TAIL -> { return p.face == Face.FRONT && p.fy < 0.4 ? tan : black; }
            case BELLY -> { return p.len > 0.85 ? tan : black; }
            default -> { return black; }
        }
    }

    private static int spots(Breed b, Pt p, int seed) {
        int white = b.base(), dark = b.third();
        if (p.region == Region.NOSE_FRONT || p.region == Region.JAW) return white;
        double v = spotField(p.ux, p.uy, seed, 0.16, 1.05);
        return v > 0 ? dark : white;
    }

    private static int patches(Breed b, Pt p, int seed) {
        int white = b.base(), spot = b.third();
        String id = b.id();
        double n = valueNoise(p.ux / 3.2, p.uy / 3.2, seed);
        switch (id) {
            case "bernhardiner" -> {
                if (p.region == Region.FACE) {
                    if (blaze(p) || p.fy > 0.6) return white;
                    return mix(spot, 0x3A1E10, 0.35); // dunkle Maske
                }
                if (p.region == Region.CHEEK) return p.up > 0.45 ? spot : white;
                if (p.region == Region.CROWN) return blaze(p) ? white : spot;
                if (p.region == Region.HEAD_BACK || p.region == Region.EAR) return spot;
                if (p.region == Region.SPINE || p.region == Region.SIDE && p.up > 0.45 && p.len > 0.25) return n > 0.18 ? spot : mix(spot, white, 0.5);
                if (p.region == Region.TAIL) return p.fy > 0.7 ? white : spot;
                return white;
            }
            case "jackrussell" -> {
                if (p.region == Region.FACE) return blaze(p) || p.fy > 0.65 ? white : spot;
                if (p.region == Region.CROWN) return blaze(p) ? white : spot;
                if (p.region == Region.CHEEK) return p.up > 0.4 ? spot : white;
                if (p.region == Region.HEAD_BACK || p.region == Region.EAR) return spot;
                if ((p.region == Region.SIDE || p.region == Region.SPINE) && p.len > 0.65 && p.up > 0.4 && n > 0.35)
                    return mix(spot, 0x2A201A, n > 0.55 ? 0.6 : 0.0);
                if (p.region == Region.TAIL && p.fy < 0.5) return spot;
                return white;
            }
            case "dogge" -> {
                double v = spotField(p.ux, p.uy, seed, 0.11, 1.75);
                if (p.region == Region.NOSE_FRONT && p.py > 0) return white;
                if (p.region == Region.EAR) return spot;
                return v > 0 ? spot : white;
            }
            default -> { // Mischling: braun mit weißen und dunklen Flecken
                int brown = b.base(), light = b.second();
                if (underside(p) || p.region == Region.PAW || blaze(p) || p.region == Region.NOSE_FRONT && p.py > 0) return light;
                if (p.region == Region.LEG && p.fy > 0.6) return light;
                if (n > 0.42) return spot;
                if (n < -0.4) return light;
                return brown;
            }
        }
    }

    private static int darkMask(Breed b, Pt p) {
        int fawn = b.base(), light = b.second(), black = b.third();
        boolean boxer = b.id().equals("boxer");
        switch (p.region) {
            case FACE -> {
                if (boxer && blaze(p) && p.fy < 0.35) return light;
                if (p.fy > 0.5) return black;
                if (p.py == 2 || p.py == 1 && (p.px <= 1 || p.px >= p.fw - 2)) return mix(black, fawn, 0.2);
                return p.fy < 0.25 ? fawn : mix(fawn, black, 0.35); // Stirnfalten
            }
            case MUZZLE_TOP, NOSE_FRONT, MUZZLE_SIDE, JAW -> { return black; }
            case CHEEK -> { return p.front > 0.55 ? mix(black, fawn, 0.25) : fawn; }
            case EAR -> { return black; }
            case CHEST -> { return boxer && p.up < 0.75 ? light : mix(fawn, light, 0.4); }
            case BELLY -> { return boxer ? light : mix(fawn, light, 0.5); }
            case PAW -> { return boxer ? light : fawn; }
            case SPINE -> { return b.id().equals("mops") ? mix(fawn, black, 0.3) : b.id().equals("leonberger") ? mix(fawn, black, 0.28) : fawn; }
            case TAIL -> { return b.id().equals("leonberger") ? mix(fawn, black, 0.2) : fawn; }
            default -> { return fawn; }
        }
    }

    private static int brindle(Breed b, Pt p, int seed) {
        int base = b.base(), light = b.second(), dark = b.third();
        boolean frenchie = b.id().equals("bulldogge");
        if (b.id().equals("akita")) return akita(b, p, seed);
        if (frenchie && (p.region == Region.CHEST && p.up < 0.7 || p.region == Region.BELLY && p.len < 0.5)) return light;
        if (isMuzzle(p.region)) return frenchie ? dark : mix(base, dark, 0.45);
        if (p.region == Region.EAR) return frenchie ? mix(base, 0xB07A70, 0.25) : mix(base, dark, 0.3);
        if (!frenchie && underside(p)) return light;
        if (p.region == Region.FACE && p.fy < 0.35 && p.fx > 0.3 && p.fx < 0.7 && !frenchie) return mix(base, light, 0.3);
        // Streifen quer zur Körperachse, leicht gewellt
        double coord = switch (p.region) {
            case SIDE, SPINE, BELLY -> p.len * 9.0 + p.up * 0.8;
            case LEG, TAIL -> p.fy * 4.0;
            default -> (p.ux + p.uy) * 0.5;
        };
        coord += valueNoise(p.ux / 2.5, p.uy / 2.5, seed) * 0.35;
        double frac = coord - Math.floor(coord);
        return frac < 0.38 ? mix(base, dark, frenchie ? 0.75 : 0.6) : base;
    }

    /**
     * Akita in Schwarz-Brindle: fast schwarzes Fell mit unregelmäßigen silbergrauen Streifen,
     * weiße Kehle, Brust, Unterkiefer, Lefzen und Pfoten (Urajiro), grau melierter Kopf.
     */
    private static int akita(Breed b, Pt p, int seed) {
        int coal = b.base(), white = b.second(), silver = b.third();
        double n = valueNoise(p.ux / 2.2, p.uy / 2.2, seed);
        switch (p.region) {
            case CHIN, JAW, PAW -> { return white; }
            case NOSE_FRONT -> { return p.py == 0 ? 0x121214 : white; }
            case MUZZLE_SIDE -> { return p.up < 0.5 ? white : mix(coal, silver, 0.35 + 0.2 * n); }
            case MUZZLE_TOP -> { return mix(coal, silver, 0.4 + 0.25 * n); }
            case CHEEK -> { if (p.up < 0.3) return white; }
            case FACE -> {
                if (p.fy > 0.8) return white;
                if (p.py == 1 && (p.px == 0 || p.px == p.fw - 1)) return mix(coal, silver, 0.55);
            }
            case CHEST -> { if (p.up < 0.85) return white; }
            case BELLY -> { if (p.len < 0.45) return white; }
            case EAR -> { return coal; }
            default -> { }
        }
        // Kopf: grau meliert statt Streifen
        if (isHead(p.region)) return n > 0.25 ? mix(coal, silver, 0.3 + 0.3 * n) : coal;
        // Körper, Beine, Schwanz: unregelmäßige silberne Streifen quer zur Körperachse
        double coord = switch (p.region) {
            case SIDE, SPINE, BELLY, REAR, CHEST -> p.len * (p.baby ? 3.2 : 4.6) + p.up * 0.35;
            case LEG -> p.fy * 2.2 + (p.frontLeg ? 0 : 0.5);
            case TAIL -> p.fy * 2.4;
            default -> (p.ux + p.uy) * 0.35;
        };
        coord += valueNoise(p.ux / 3.0, p.uy / 4.0, seed + 5) * 0.28;
        double frac = coord - Math.floor(coord);
        double width = p.region == Region.LEG ? 0.3 : 0.42;
        if (frac < width) {
            // Streifen zur Mitte hin heller, an den Rändern weicher
            double edge = 1 - Math.abs(frac / width - 0.5) * 2;
            return mix(coal, silver, 0.38 + 0.35 * edge);
        }
        if (p.region == Region.TAIL && p.face == Face.FRONT) return mix(coal, silver, 0.3);
        return coal;
    }

    /** Australian Shepherd in Blue Merle: marmoriertes Grau mit schwarzen Flecken, weiße Blesse/Kragen, kupferne Abzeichen. */
    private static int merle(Breed b, Pt p, int seed) {
        int blue = b.base(), white = b.second(), black = b.third(), copper = 0xB4622C;
        // weiße Abzeichen wie beim Bicolor
        if (p.region == Region.CHEST || p.region == Region.PAW || blaze(p)
                || p.region == Region.BELLY && p.len < 0.5 || p.mane && p.region == Region.SIDE && p.up < 0.45) return white;
        if (p.region == Region.JAW || p.region == Region.CHIN) return white;
        if (p.region == Region.NOSE_FRONT) return p.py == 0 ? 0x1A1414 : white;
        if (p.region == Region.MUZZLE_TOP) return p.fy > 0.6 ? white : copper;
        // kupferne Abzeichen: Wangen, über den Augen, Beine unten
        if (p.region == Region.MUZZLE_SIDE) return p.up < 0.5 ? white : copper;
        if (p.region == Region.CHEEK && p.up < 0.55) return copper;
        if (p.region == Region.FACE) {
            if (p.py == 1 && (p.px == 0 || p.px == p.fw - 1)) return copper;
            if (p.fy > 0.7) return copper;
        }
        if (p.region == Region.LEG && p.fy > 0.55) return p.fy > 0.75 ? white : copper;
        if (p.region == Region.TAIL && p.fy > 0.8) return white;
        // marmorierte Grundfläche mit schwarzen Flecken unterschiedlicher Größe
        double big = valueNoise(p.ux / 3.4, p.uy / 3.4, seed);
        double fine = valueNoise(p.ux / 1.6, p.uy / 1.6, seed + 9);
        if (big > 0.32 || fine > 0.62) return mix(black, blue, 0.08);
        if (big > 0.18) return mix(blue, black, 0.55);
        return fine < -0.45 ? mix(blue, white, 0.35) : blue;
    }

    private static int urajiro(Breed b, Pt p) {
        int red = b.base(), cream = b.second();
        switch (p.region) {
            case FACE -> {
                if (p.py == 1 && (p.px == 0 || p.px == p.fw - 1)) return cream;
                return p.fy > 0.55 ? cream : red;
            }
            case CHEEK -> { return p.up < 0.5 && p.front > 0.3 ? cream : red; }
            case MUZZLE_TOP -> { return p.fy > 0.4 ? cream : mix(red, cream, 0.4); }
            case NOSE_FRONT, MUZZLE_SIDE, JAW, CHIN, BELLY -> { return cream; }
            case CHEST -> { return p.up < 0.8 ? cream : red; }
            case SIDE -> { return p.up < 0.28 ? cream : red; }
            case LEG -> { return p.fy > 0.55 ? cream : red; }
            case PAW -> { return cream; }
            case TAIL -> { return p.face == Face.FRONT || p.fy > 0.8 ? cream : red; }
            default -> { return red; }
        }
    }

    // ------------------------------------------------------------------ Details (Augen, Nase)

    private static int details(Breed b, Mood mood, Box box, Pt p, int c) {
        if (p.region == null) return c;
        if (p.region == Region.NOSE) return noseLeather(p);
        if (p.region == Region.FACE) {
            boolean overEye = isEyeColumn(p.px, p.fw);
            if (p.brow) {
                // Augenbrauenwulst: oben im Licht, unten Schatten über dem Auge
                if (mood == Mood.ANGRY && overEye) c = shade(c, 0.6);
                if (p.face == Face.TOP) return shade(c, 1.07);
                if (p.face == Face.BOTTOM) return shade(c, 0.55);
                return c;
            }
            if (p.py == eyeRow && overEye) return eye(b, mood, p, c);
            // Oberlid: dunkle Texelreihe direkt über dem Auge, gibt Tiefe und Ausdruck
            if (p.py == eyeRow - 1 && overEye && p.qy == eyeRow * S - 1) return shade(c, mood == Mood.ANGRY ? 0.5 : 0.78);
            if (mood == Mood.ANGRY && p.py == eyeRow - 1 && (p.px == eyeInset + 1 || p.px == p.fw - 2 - eyeInset)) {
                return shade(c, 0.55); // böse Augenbrauen
            }
            // Tränenrinne: innerer Augenwinkel leicht dunkler
            if (p.py == eyeRow + 1 && p.qy == (eyeRow + 1) * S && (p.qx == (eyeInset + 2) * S - 1 || p.qx == (p.fw - 2 - eyeInset) * S)) {
                return shade(c, 0.82);
            }
        }
        if (p.region == Region.NOSE_FRONT) {
            if (p.py == 0) return noseLeather(p);
            double mid = (p.qw - 1) / 2.0;
            if (Math.abs(p.qx - mid) < 0.6 && p.qy < p.qh - 1) return shade(c, 0.66);      // Nasenrinne (Philtrum)
            if (p.qy == p.qh - 1) return mix(c, 0x1A1212, hasJaw ? 0.55 : 0.4);              // Maulspalte
        }
        if (p.region == Region.MUZZLE_SIDE && box.kind() == Kind.SNOUT) {
            // Lefzenlinie unten an der Oberschnauze, Mundwinkel hinten leicht nach oben gezogen
            int lip = hasJaw ? p.qh - 1 : Math.max(1, (int) Math.round(p.qh * 0.7));
            if (p.qy == lip || (p.front < 0.18 && p.qy == lip - 1)) return mix(c, 0x1C1414, 0.6);
            // Schnurrhaarpolster: feine dunkle Punkte vorn an der Oberlippe
            if (p.front > 0.45 && p.qy < lip && p.qy >= lip - 3 && (p.gx + 2 * p.gy) % 3 == 0 && hash(p.gx, p.gy, 41) > 0.45) {
                return shade(c, 0.8);
            }
        }
        if (p.region == Region.JAW && p.face == Face.FRONT && p.qy == 0) return mix(c, 0x1C1414, 0.35);
        if (box.kind() == Kind.PAW) return paw(p, c);
        if (p.innerEar) return innerEar(p, c);
        return c;
    }

    private static boolean isEyeColumn(int px, int fw) {
        return px >= eyeInset && px <= eyeInset + 1 || px <= fw - 1 - eyeInset && px >= fw - 2 - eyeInset;
    }

    /**
     * Auge: 2×1 Modellpixel = 4×2 Texel. Dunkler Lidrand außen, Iris, Pupille und ein weißer Lichtpunkt
     * (bei beiden Augen auf derselben Seite, wie von einer Lichtquelle).
     */
    private static int eye(Breed b, Mood mood, Pt p, int c) {
        int start = p.px <= eyeInset + 1 && p.px >= eyeInset ? eyeInset * S : (p.fw - 2 - eyeInset) * S;
        int lx = p.qx - start, ly = p.qy - eyeRow * S;
        int rim = mix(c, 0x120D0B, 0.82);
        if (lx <= 0 || lx >= 2 * S - 1) return rim;
        boolean top = ly == 0;
        if (mood == Mood.ANGRY) return top ? 0xC42828 : (lx == 1 ? 0x7A1414 : 0x2A0707);
        int iris = b.eye();
        boolean dark = luminance(iris) < 70;
        if (top) return lx == 1 ? (dark ? mix(iris, 0xFFFFFF, 0.1) : iris) : 0xF7F6F0;
        return lx == 1 ? shade(iris, dark ? 0.8 : 0.88) : 0x0A0807;
    }

    /** Nasenspiegel: dunkles, genarbtes Leder mit nassem Glanzlicht oben und zwei Nasenlöchern vorn. */
    private static int noseLeather(Pt p) {
        int base = shade(0x1B1616, 1 + (hash(p.gx, p.gy, 77) - 0.5) * 0.3);
        double mid = (p.qw - 1) / 2.0;
        switch (p.face) {
            case TOP -> {
                boolean front = p.qy >= p.qh - 1;
                if (front && Math.abs(p.qx - mid) <= 0.6) return 0x8C8484;             // Glanzpunkt
                if (front && Math.abs(p.qx - mid) <= 1.6) return 0x463E3E;
                return shade(base, 1.15);
            }
            case FRONT -> {
                if (p.qy == 0) return Math.abs(p.qx - mid) <= 0.6 ? 0x5A5252 : shade(base, 1.2);
                boolean nostril = p.qw >= 6 ? (p.qx == 1 || p.qx == p.qw - 2) : p.qw >= 4 ? (p.qx == 0 || p.qx == p.qw - 1) : true;
                if (p.qy == p.qh - 1 && nostril) return 0x060404;
                if (Math.abs(p.qx - mid) < 0.6) return shade(base, 0.7);                  // Mittelrinne
                return base;
            }
            case BOTTOM -> { return shade(base, 0.6); }
            default -> { return p.qy == 0 ? shade(base, 1.15) : base; }
        }
    }

    /** Pfote: Zehen mit Krallen vorn, Zehenrillen oben, Ballen unten. */
    private static int paw(Pt p, int c) {
        int claw = luminance(c) > 150 ? 0xA89A88 : 0x24201E;
        switch (p.face) {
            case FRONT -> {
                boolean edge = p.qx == 0 || p.qx == p.qw - 1;
                if (p.qy == p.qh - 1) return edge ? shade(c, 0.82) : claw;
                if (p.qw >= 6 && (p.qx == p.qw / 2 - 1 || p.qx == p.qw / 2)) return shade(c, 0.86); // Zehenrille
                return shade(c, edge ? 0.9 : 1.04);
            }
            case TOP -> {
                boolean toes = p.fy > 0.6;
                if (toes && p.qw >= 4 && (p.qx % 2 == 1) && p.qx < p.qw - 1) return shade(c, 0.84);
                return c;
            }
            case BOTTOM -> {
                // dezent: im Sitzen zeigen die Sohlen der eingeklappten Hinterbeine nach vorn
                int pad = mix(shade(c, 0.62), 0x4A3530, 0.55);
                int fur = shade(c, 0.86);
                boolean inner = p.qx > 0 && p.qx < p.qw - 1;
                if (p.fy > 0.8) return (inner && p.qx % 2 == 1) ? pad : fur;   // Zehenballen
                if (inner && p.fy > 0.3 && p.fy < 0.6) return pad;              // Hauptballen
                return fur;
            }
            default -> {
                if (p.qy == p.qh - 1 && p.face != Face.BACK) return shade(c, 0.82);
                return c;
            }
        }
    }

    /** Innenohr bei Steh-/Kippohren: rosige Haut in der Mitte, Rand mit Fell, helle Haarbüschel. */
    private static int innerEar(Pt p, int c) {
        boolean rim = p.qx == 0 || p.qx == p.qw - 1 || p.qy == 0;
        if (rim) return shade(c, 0.95);
        int skin = mix(c, 0xC98C80, 0.45);
        double depth = p.fy;                                     // unten tiefer im Ohr, dunkler
        int col = shade(skin, 1.0 - 0.18 * depth);
        if (hash(p.gx, p.gy, 53) > 0.72) col = mix(col, 0xF2E8DC, 0.35);
        return col;
    }

    // ------------------------------------------------------------------ Icons (16x16 Kopfportrait)

    private static final String[] ICON = {
            "................",
            "................",
            ".KK..........KK.",
            ".KKK........KKK.",
            ".KKKFFFFFFFFKKK.",
            "..KFFFFFFFFFFK..",
            "..FFFFFFFFFFFF..",
            "..FFEEFFFFEEFF..",
            "..FFEEFFFFEEFF..",
            "..CCCCMMMMCCCC..",
            "..CCCMMMMMMCCC..",
            "...CCMMNNMMCC...",
            "...CCMMNNMMCC...",
            "....CMMMMMMC....",
            ".....JJJJJJ.....",
            "................",
    };

    public static BufferedImage icon(Breed b) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int seed = b.id().hashCode();
        int[][] rgb = new int[16][16];
        boolean[][] solid = new boolean[16][16];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                char ch = ICON[y].charAt(x);
                if (ch == '.') continue;
                solid[y][x] = true;
                Pt p = new Pt();
                p.tx = x;
                p.ty = y;
                p.ux = x;
                p.uy = y;
                p.gx = x;
                p.gy = y;
                p.fw = 6;
                p.fh = 6;
                p.face = Face.FRONT;
                switch (ch) {
                    case 'K' -> p.region = Region.EAR;
                    case 'F', 'E' -> {
                        p.region = Region.FACE;
                        p.fx = (x - 2) / 11.0;
                        p.fy = (y - 4) / 5.0 * 0.5;
                        p.px = (int) Math.round(p.fx * 5);
                        p.py = y <= 5 ? 0 : y <= 6 ? 1 : 2;
                    }
                    case 'C' -> {
                        p.region = Region.FACE;
                        p.fx = (x - 2) / 11.0;
                        p.fy = 0.6 + (y - 9) / 5.0 * 0.4;
                        p.px = (int) Math.round(p.fx * 5);
                        p.py = 4;
                    }
                    case 'M', 'N' -> {
                        p.region = Region.MUZZLE_TOP;
                        p.fx = 0.5;
                        p.fy = 0.7;
                        p.px = 0;
                        p.py = 0;
                        p.fw = 3;
                        p.fh = 4;
                    }
                    case 'J' -> { p.region = Region.JAW; p.up = 0; }
                    default -> p.region = Region.FACE;
                }
                int c = color(b, p, seed);
                if (ch == 'E') {
                    boolean highlight = (x == 4 || x == 10) && y == 7;
                    boolean darkEye = luminance(b.eye()) < 70;
                    c = highlight ? 0xF4F4F4 : (darkEye ? 0x16100C : b.eye());
                    if (!highlight && !darkEye && y == 8) c = shade(b.eye(), 0.6);
                }
                if (ch == 'N') c = (x == 7 && y == 11) ? 0x4A3E3E : 0x161212;
                if (ch == 'K' && b.pattern() == Pattern.SPOTS) c = b.third();
                rgb[y][x] = c;
            }
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if (!solid[y][x]) continue;
                boolean edge = x == 0 || y == 0 || x == 15 || y == 15
                        || !solid[y - 1][x] || !solid[y + 1][x] || !solid[y][x - 1] || !solid[y][x + 1];
                int c = rgb[y][x];
                if (edge) c = shade(c, 0.62);
                img.setRGB(x, y, 0xFF000000 | c);
            }
        }
        return img;
    }

    // ------------------------------------------------------------------ Helfer

    static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int shade(int c, double f) {
        int r = clamp((int) Math.round(((c >> 16) & 255) * f));
        int g = clamp((int) Math.round(((c >> 8) & 255) * f));
        int b = clamp((int) Math.round((c & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    static double luminance(int c) {
        return 0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255);
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    static double hash(int x, int y, int seed) {
        long h = x * 374761393L + y * 668265263L + seed * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    /** Glattes Rauschen im Bereich -1..1. */
    static double valueNoise(double x, double y, int seed) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        double fx = x - x0, fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        double a = hash(x0, y0, seed), b = hash(x0 + 1, y0, seed);
        double c = hash(x0, y0 + 1, seed), d = hash(x0 + 1, y0 + 1, seed);
        double v = (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy;
        return v * 2 - 1;
    }

    /** Punktfeld: > 0 innerhalb eines Flecks. density = Anteil Zellen mit Fleck, radius in Pixeln. */
    static double spotField(double x, double y, int seed, double density, double radius) {
        int cell = 3;
        int cx = (int) Math.floor(x / cell), cy = (int) Math.floor(y / cell);
        double best = -1;
        for (int oy = -1; oy <= 1; oy++) {
            for (int ox = -1; ox <= 1; ox++) {
                int gx = cx + ox, gy = cy + oy;
                if (hash(gx, gy, seed + 7) > density * 3.2) continue;
                double sx = gx * cell + hash(gx, gy, seed + 11) * cell;
                double sy = gy * cell + hash(gx, gy, seed + 13) * cell;
                double r = radius * (0.7 + hash(gx, gy, seed + 17) * 0.6);
                double dist = Math.hypot(x + 0.5 - sx, y + 0.5 - sy);
                best = Math.max(best, r - dist);
            }
        }
        return best;
    }
}
