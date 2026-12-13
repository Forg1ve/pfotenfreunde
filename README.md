# Pfotenfreunde – Forge 1.20.1

Forge-Version von Pfotenfreunde für Minecraft 1.20.1 (Forge 47.x), z. B. für das Modpack MC Eternal 2.

- 32 Hunderassen mit **eigenen 3D-Modellen** (Kopf, Schnauze, Ohren, Schwanz und Statur je Rasse) und Texturen
- Tierheim, Pflege, Training, Elixiere, Aura
- Reiten mit Schwimmen (Wasser überqueren), kein Fallschaden
- Seelen-Ritual, Verträge, Rufliste (Schleichen + Linksklick)

**Installation:** `pfotenfreunde-<version>.jar` in den `mods`-Ordner – auf dem Server **und** bei jedem Spieler.
Einstellungen: `world/serverconfig/pfotenfreunde-server.toml` (Server) und `config/pfotenfreunde-client.toml`
(Client: `eigene_modelle = false` zeichnet alle Hunde wieder mit dem Wolfsmodell).

**Bedienung:** Rechtsklick = Sitz/Folgen, Schleichen + Rechtsklick = Hundemenü, Schleichen + Linksklick in die Luft = Rufliste.
Läuft zusammen mit Domestication Innovation, Quark (Hunde streicheln) und Citadel – die Mods schalten bei Wölfen
das Folgen bzw. das Schleichen-Rechtsklick-Menü ab, Pfotenfreunde-Hunde sind davon ausgenommen.

**Bauen:** JDK 17, `./gradlew build` → `build/libs/`.

**Modelle:** gebaut in Blender mit `tools/blender/dog_shapes.py` (Archetypen + Werte je Rasse: Schnauzenform,
Ohren, Rute, Sprunggelenk, Vorbrust/Halskrause). Exportieren im Hintergrund:

    blender -b --factory-startup --python tools/blender/dog_shapes.py -- export

schreibt `assets/pfotenfreunde/dogmodels/<rasse>.json`. Dabei rechnet `tools/blender/dog_rig.py` die Spiel-Animationen
(Sitzen, Rennen, Wedeln, Kopf drehen/senken, Schnüffeln) nach und trägt je Rasse Korrekturwerte gegen Clipping ins
`rig` ein; `python tools/blender/pose_check.py [Ordner]` zeigt die verbleibenden Durchdringungen je Rasse und Pose.
Texturen (2 Texel je Modellpixel, Fellrichtung, Unterwolle, Abzeichen, Augen mit Glanzlicht, Nasenspiegel, Pfoten)
malt `./gradlew genModelTextures` (`textures/entity/dogmodel/`). Prüfen: `./gradlew runGallery` (Testserver auf
Port 25566) speichert Screenshots aller Rassen (Seite, vorn, Rennen, Schnüffeln, Sitzen) in `run/screenshots/`;
`./gradlew runSelfTest` spielt Menü, Folgen, Füttern, Ball, Reiten, Schwimmen und Tierheim automatisch durch
(`run/selftest.log`, mit `-Pcompat` zusammen mit den Mods aus `compat-mods/`).

Die Paper-Version liegt auf dem Branch `main`.
