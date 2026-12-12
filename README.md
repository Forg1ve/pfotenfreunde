# 🐾 Pfotenfreunde – Hunde-Plugin für Paper 26.3

32 Hunderassen mit **eigenen Texturen** (erwachsen + Welpe + wütend), eigener Größe, eigenem Tempo,
eigenen Talenten, Pflege-System und einem Trainings-Minispiel mit 8 Fähigkeiten.

Kein Client-Mod nötig: Das Plugin baut beim Start automatisch ein Ressourcenpaket und schickt es jedem
Spieler. Läuft mit **Vanilla, Lunar Client, Badlion, Feather** – auf **Windows, macOS und Linux**.

## Installation

1. `build/libs/Pfotenfreunde-1.1.1.jar` in den `plugins`-Ordner deines Paper-26.3-Servers legen.
2. Server **neu starten** (kein `/reload` – die Rassen werden beim Start als Wolfsvarianten registriert).
3. **Port 8164 (TCP) freigeben** (Router / Firewall / Hoster-Panel). Darüber lädt der Client das Ressourcenpaket.
   - Kein Port frei? `plugins/Pfotenfreunde/Pfotenfreunde-Ressourcenpaket.zip` irgendwo hochladen
     (z. B. GitHub-Release) und den Direkt-Link in `config.yml → ressourcenpaket.externe-url` eintragen.
   - Hinter Velocity/BungeeCord: `ressourcenpaket.oeffentliche-adresse` setzen.

## Für Spieler

| Aktion | Wie |
|---|---|
| Hund adoptieren | `/hund tierheim` (der erste Hund ist gratis, danach Smaragde) |
| Hund-Menü | **Schleichen + Rechtsklick** auf deinen Hund, oder `/hund menu` |
| Sitz / Auf | normaler Rechtsklick (wie Vanilla) |
| Füttern | Rechtsklick mit **Hundeleckerli** oder Fleisch |
| Hund beruhigen | Greift ein Hund einen Spieler an: Rechtsklick mit **Hundeleckerli** (Besitzer oder der angegriffene Spieler, siehe `beruhigen` in der config) |
| Bürsten | Rechtsklick mit der **Fellbürste** |
| Apportieren | **Tennisball** werfen (Rechtsklick) – der Hund bringt ihn zurück |
| Alle Hunde rufen | **Hundepfeife** (Schleichen + Pfeife = Sitz für alle) oder `/hund rufen` |
| Wer gerufen wird | **Schleichen + Linksklick** (mit Pfeife oder leerer Hand in die Luft) oder `/hund rufliste` – dauerhaft pro Hund |
| Reiten | Hund-Menü → **Reitmodus** oder `/hund reiten`, dann **Rechtsklick** auf den Hund |
| Übersicht | `/hund` bzw. `/hund liste` |

| Hund weitergeben | Hund-Menü → **📜 Besitz übertragen** → Vertrag ausstellen |

**Normale Wölfe bleiben unangetastet:** Bereits gezähmte Wölfe und alle Biom-Wölfe (Ashen, Black, Chestnut,
Rusty, Snowy, Spotted, Striped, Woods) werden nie verändert. Nur wer einen wilden *Standard-Wolf* (Taiga-Wolf)
neu zähmt, bekommt im Chat einen Knopf **[Ja, Rasse zuweisen]** – ohne Klick bleibt es ein normaler Wolf
(einstellbar: `frisch-gezaehmte-woelfe: anbieten | automatisch | aus`). Welpen von Rassehunden erben die Rasse.

### Hundeverträge
Im Hund-Menü **📜 Besitz übertragen** stellt der Besitzer einen Vertrag aus – optional nur für einen bestimmten
Spieler und optional mit Preis (in der Adoptions-Währung, max. `vertraege.max-preis`). Den Vertrag (ein Item)
gibt man dem neuen Besitzer; der unterschreibt per **Rechtsklick** und bestätigt im Dialog. Dann wird bezahlt,
der Hund gehört ihm und kommt zu ihm (auch aus nicht geladenen Chunks). Training bleibt erhalten, die Bindung beginnt neu.
- Jeder Vertrag gilt nur einmal. Ein neuer Vertrag macht ältere für denselben Hund ungültig.
- Der Aussteller kann seinen Vertrag per Rechtsklick **widerrufen**.
- Stirbt der Hund oder wird er abgegeben, werden offene Verträge ungültig.
- Ist der Verkäufer offline, bekommt er sein Geld beim nächsten Einloggen. Alles steht in `vertraege.yml`.

### Zusammen mit dem Rucksack-Plugin
Beide Pakete vertragen sich (eigene Namespaces `rucksack:` / `pfotenfreunde:`, beide werden zusätzlich geladen, keines ersetzt das andere).
Einfacher: `Rucksack-Ressourcenpaket.zip` nach `plugins/Pfotenfreunde/zusatzpakete/` legen und beim Rucksack-Plugin
`ressourcenpaket.url` leer lassen – dann gibt es nur **ein** Paket, ohne mc-packs.net. (Die Rucksack-Warnung
„Kein Ressourcenpaket eingetragen“ im Log kann man dann ignorieren.)

### Rezepte
- **Hundeleckerli ×4**: Weizen + Knochenmehl + beliebiges Fleisch (formlos)
- **Tennisball ×2**: 4 Schleimbälle um 1 Wolle (Kreuz)
- **Hundepfeife**: 4 Eisenklumpen + 1 Faden
- **Fellbürste**: 3 Wolle oben, 2 Stöcke darunter

### Training
Im Hund-Menü → **Training** → Fähigkeit wählen. Der Hund wartet auf dein Zeichen.
Sobald **JETZT!** erscheint: schnell **Rechtsklick auf den Hund** oder **F** drücken (das Leckerli ist die Belohnung).
Zu früh oder zu spät zählt nicht, sehr schnelle Reaktionen sind *Perfekt* (+50 % XP), 5/5 Treffer = +25 % Bonus.
Talent der Rasse, Laune, Hunger und Bindung beeinflussen XP und Reaktionsfenster.
Hunde lernen auch nebenbei: Bälle holen (Apportieren), Monster besiegen (Kampf/Bewachen), Schnüffeln, Mitlaufen (Bei Fuß).

| Fähigkeit | Wirkung |
|---|---|
| Gehorsam | Grundlage – andere Fähigkeiten max. Gehorsam+2. Lv1: Bewachen, Lv2: Pfeife ruft über jede Entfernung |
| Bei Fuß | +6 % Laufgeschwindigkeit pro Stufe; ab Lv1 Zusatz „Bei Fuß“: bleibt dicht neben dir |
| Apportieren | Ball holen; ab Lv1 sammelt er herumliegende Beute für dich ein |
| Bewachen | Ort bewachen oder Begleitschutz: greift feindliche Monster an (Radius 6 + 2/Stufe) |
| Kampf | +1 Schaden pro Stufe, ab Lv4 Rückstoß |
| Spürnase | Schnüffeln lässt Monster leuchten; ab Lv3 Erz-Spur, Lv5 Diamanten/Antiker Schrott |
| Kunststücke | Pfote, Rolle, Sprung, Tanz, Salto |
| Robustheit | +4 Leben und +3 Rüstungspunkte pro Stufe, Selbstheilung |
| Elixiere | Weitere Plätze für Trank-Effekte (siehe unten) |
| Aura | Aura-Modus: Monster bleiben 20 Blöcke fern; jede Stufe wirkt auf mehr Arten |

### Modi kombinieren
Grundmodus: **Folgen**, **Sitz** oder **Ort bewachen**. Dazu lassen sich Zusätze einschalten:
**Bei Fuß** (ab Bei Fuß Lv1; bleibt ganz dicht an deiner Seite statt herumzulaufen), **Begleitschutz** (mit Folgen; greift Monster rund um dich an, ab Bewachen Lv1) und **Aura** (mit jedem Modus, ab Aura Lv1, kostet etwas Energie – `aura.energie-pro-minute`).
Hunde greifen grundsätzlich nur feindliche Monster an – nie Villager, Tiere, Golems oder friedliche/neutrale Mobs.

### Trank-Effekte
Feuerresistenz, Regeneration, Stärke, Schnelligkeit, Resistenz, Wasseratmung, Sprungkraft, Sanfter Fall.
Platz 1 von Anfang an; Platz 2: Elixiere Lv2 + Hund Lv8; Platz 3: Elixiere Lv4 + Hund Lv18; Platz 4: Elixiere Lv5 + Hund Lv30
(Hund-Stufe = Summe aller Fähigkeitsstufen, max. 50).

### Rüstung
Jeder Hund hat Rüstungspunkte (2 + 3 × Robustheit). Jeder Treffer nutzt sie ab, 8 Sekunden nach dem letzten Kampf füllen sie sich wieder auf.

### Reitmodus
Ausgewachsene Hunde ab **Gehorsam Lv1** (`reiten.min-gehorsam`) wachsen im Reitmodus auf Reitgröße (2,3- bis 3,4-fach).
**Rechtsklick** (ohne Schleichen, ohne Plugin-Item) zum Aufsitzen, **WASD** lenken, **Leertaste** springen,
**Sprinten** = schneller (kostet etwas Energie), **Schleichen** = absteigen. Tempo hängt von Rasse und Bei Fuß ab,
Reiten trainiert Bei Fuß. Weder Hund noch Reiter bekommen Fallschaden – auch nicht beim Absteigen in der Luft.
Ausschalten über denselben Knopf: der Hund schrumpft wieder.

### Seele und Erweckungsritual
Stirbt ein Hund, bekommt der Besitzer seine **Seele** ins Inventar (offline: beim nächsten Login). Rezept für das **Erweckungsritual**:
Ghast-Träne oben, Goldener Apfel – Seele – Goldener Apfel in der Mitte, Knochenblock unten. Rechtsklick auf den Boden
holt den Hund mit allen Fähigkeiten, Training und Bindung zurück. Nur der Besitzer kann das Ritual durchführen.

### Rassen
Labrador, Golden Retriever, Deutscher Schäferhund, Husky, Dackel, Beagle, Border Collie, Pudel, Dalmatiner,
Bernhardiner, Rottweiler, Dobermann, Mops, Chihuahua, Windhund, Shiba Inu, Corgi, Französische Bulldogge,
Deutsche Dogge, Berner Sennenhund, Jack Russell Terrier, Samojede, Boxer, Akita Inu (gestromt), Sheltie, Australian Shepherd (Blue Merle), Holländischer Schäferhund, Leonberger, Malinois, Kangal, Greyhound, Mischling.
Im Tierheim kann man mit den Pfeilen unten zwischen den Seiten blättern.

## Admin
- `/hund admin items [Spieler]` – Starter-Set (Leckerli, Bälle, Pfeife, Bürste)
- `/hund admin geben <rasse> [Spieler]` – Hund schenken
- `/hund admin rassen` – alle 32 Rassen als Schaufenster vor dir spawnen
- `/hund admin max` – nächsten eigenen Hund auf alle Fähigkeiten Lv5 setzen und ausgewachsen machen (zum Testen)
- Rechte: `pfotenfreunde.admin`, `pfotenfreunde.unbegrenzt` (kein Hunde-Limit), `pfotenfreunde.gratis`

Einstellungen (Preise, Währung, Limits, Hunger-Tempo, Trainings-Runden …) in `plugins/Pfotenfreunde/config.yml`.
Hundedaten liegen direkt am Tier (überleben Neustarts), das Verzeichnis in `hunde.yml`.

## Bauen

- **Windows:** `bauen.bat` doppelklicken (nutzt das JDK 25 aus `Desktop\tools`).
- **macOS:** `macOS/Plugin-bauen.command` doppelklicken (braucht Java 25: `brew install --cask temurin@25`).
  Beim ersten Mal ggf. Rechtsklick → *Öffnen*, weil das Skript nicht signiert ist.
- **Linux/macOS Terminal:** `./build.sh`

### Testserver auf dem Mac
`macOS/Testserver-starten.command` lädt Paper 26.3, kopiert das Plugin hinein und startet einen lokalen Server
(fragt vorher nach der Minecraft-EULA). Im Lunar Client dann mit `localhost` verbinden. Läuft auf Apple Silicon und Intel.
