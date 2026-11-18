package de.pfotenfreunde.tex;

import de.pfotenfreunde.PfotenBootstrap;
import de.pfotenfreunde.breed.Breed;
import de.pfotenfreunde.breed.Breeds;
import de.pfotenfreunde.item.CustomItems;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Baut das Ressourcenpaket komplett im Speicher: Hundetexturen, Rassen-Icons und Item-Modelle.
 * Die Einträge haben feste Zeitstempel, damit der Hash zwischen Neustarts gleich bleibt
 * (Spieler müssen das Paket dann nicht jedes Mal neu laden).
 */
public final class PackBuilder {

    public record Pack(byte[] data, byte[] sha1, String sha1Hex) {
    }

    private static final long FIXED_TIME = 1_700_000_000_000L;
    private static final String NS = PfotenBootstrap.NS;

    private PackBuilder() {
    }

    public static Pack build(String version) throws IOException {
        return build(version, java.util.List.of(), null);
    }

    /**
     * @param extras weitere Ressourcenpakete (ZIP), die mit eingebaut werden – z. B. das Rucksack-Paket.
     *               pack.mcmeta/pack.png werden übersprungen, bei doppelten Pfaden gewinnt Pfotenfreunde.
     */
    public static Pack build(String version, java.util.List<java.io.File> extras, java.util.logging.Logger log) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        java.util.Set<String> written = new java.util.HashSet<>();
        try (ZipOutputStream zip = new ZipOutputStream(bytes) {
            @Override
            public void putNextEntry(ZipEntry e) throws IOException {
                written.add(e.getName());
                super.putNextEntry(e);
            }
        }) {
            text(zip, "pack.mcmeta", """
                    {
                      "pack": {
                        "description": "§6Pfotenfreunde §7%s – Hunderassen",
                        "min_format": 84,
                        "max_format": 999
                      }
                    }
                    """.formatted(version));
            Breed husky = Breeds.byId("husky");
            png(zip, "pack.png", upscale(DogTextures.icon(husky), 64));

            for (Breed breed : Breeds.all()) {
                for (DogTextures.Mood mood : DogTextures.Mood.values()) {
                    String type = mood.name().toLowerCase(java.util.Locale.ROOT);
                    png(zip, texture(PfotenBootstrap.texturePath(breed, type)), DogTextures.adult(breed, mood));
                    png(zip, texture(PfotenBootstrap.texturePath(breed, type + "_baby")), DogTextures.baby(breed, mood));
                }
                itemModel(zip, "breed/" + breed.id(), DogTextures.icon(breed));
            }
            itemModel(zip, CustomItems.Type.LECKERLI.model, Icons.draw(Icons.LECKERLI));
            itemModel(zip, CustomItems.Type.BALL.model, Icons.draw(Icons.BALL));
            itemModel(zip, CustomItems.Type.PFEIFE.model, Icons.draw(Icons.PFEIFE));
            itemModel(zip, CustomItems.Type.BUERSTE.model, Icons.draw(Icons.BUERSTE));
            itemModel(zip, "herz", Icons.draw(Icons.HERZ));
            itemModel(zip, "vertrag", Icons.draw(Icons.VERTRAG));
            itemModel(zip, "seele", Icons.draw(Icons.SEELE));
            itemModel(zip, "ritual", Icons.draw(Icons.RITUAL));
            for (java.io.File extra : extras) mergeExtra(zip, extra, written, log);
        }
        byte[] data = bytes.toByteArray();
        byte[] sha1;
        try {
            sha1 = MessageDigest.getInstance("SHA-1").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        return new Pack(data, sha1, HexFormat.of().formatHex(sha1));
    }

    private static void mergeExtra(ZipOutputStream zip, java.io.File file, java.util.Set<String> written, java.util.logging.Logger log) throws IOException {
        int added = 0, skipped = 0;
        try (java.util.zip.ZipFile in = new java.util.zip.ZipFile(file)) {
            java.util.Enumeration<? extends ZipEntry> en = in.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName().replace('\\', '/');
                if (e.isDirectory() || name.equals("pack.mcmeta") || name.equals("pack.png") || !name.startsWith("assets/")) continue;
                if (written.contains(name)) {
                    skipped++;
                    continue;
                }
                try (java.io.InputStream data = in.getInputStream(e)) {
                    entry(zip, name, data.readAllBytes());
                }
                added++;
            }
        } catch (IOException ex) {
            if (log != null) log.warning("Zusatzpaket " + file.getName() + " konnte nicht gelesen werden: " + ex.getMessage());
            return;
        }
        if (log != null) log.info("Zusatzpaket " + file.getName() + " eingebaut (" + added + " Dateien"
                + (skipped > 0 ? ", " + skipped + " doppelte übersprungen" : "") + ").");
    }

    private static String texture(String path) {
        return "assets/" + NS + "/textures/" + path + ".png";
    }

    private static void itemModel(ZipOutputStream zip, String name, BufferedImage icon) throws IOException {
        text(zip, "assets/" + NS + "/items/" + name + ".json", """
                {
                  "model": {
                    "type": "minecraft:model",
                    "model": "%s:item/%s"
                  }
                }
                """.formatted(NS, name));
        text(zip, "assets/" + NS + "/models/item/" + name + ".json", """
                {
                  "parent": "minecraft:item/generated",
                  "textures": {
                    "layer0": "%s:item/%s"
                  }
                }
                """.formatted(NS, name));
        png(zip, texture("item/" + name), icon);
    }

    /** Nächster-Nachbar-Vergrößerung ohne AWT-Toolkit (läuft headless auf jedem Server, auch macOS). */
    private static BufferedImage upscale(BufferedImage src, int size) {
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                out.setRGB(x, y, src.getRGB(x * src.getWidth() / size, y * src.getHeight() / size));
            }
        }
        return out;
    }

    private static void entry(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTime(FIXED_TIME);
        zip.putNextEntry(e);
        zip.write(data);
        zip.closeEntry();
    }

    private static void text(ZipOutputStream zip, String name, String content) throws IOException {
        entry(zip, name, content.getBytes(StandardCharsets.UTF_8));
    }

    private static void png(ZipOutputStream zip, String name, BufferedImage img) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        entry(zip, name, out.toByteArray());
    }
}
