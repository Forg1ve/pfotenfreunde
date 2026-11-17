#!/bin/bash
# Pfotenfreunde – lokaler Paper-26.3-Testserver auf dem Mac (Doppelklick im Finder).
# Lädt Paper herunter, kopiert das Plugin hinein und startet den Server.
# Verbinden im Lunar Client / Vanilla mit:  localhost
set -e
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SERVER="$ROOT/testserver"
mkdir -p "$SERVER/plugins"
cd "$SERVER"

if [ -x /usr/libexec/java_home ] && JH=$(/usr/libexec/java_home -v 25+ 2>/dev/null); then export JAVA_HOME="$JH"; fi
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if ! "$JAVA" -version 2>&1 | grep -q 'version "2[5-9]'; then
  echo "❌ Java 25 fehlt:  brew install --cask temurin@25"
  read -r -p "Enter zum Schließen …"; exit 1
fi

if [ ! -f paper.jar ]; then
  echo "⬇️  Lade Paper 26.3 …"
  URL=$(curl -fsSL -H "User-Agent: pfotenfreunde-testserver" \
        https://fill.papermc.io/v3/projects/paper/versions/26.3/builds/latest \
        | grep -o '"url":"[^"]*"' | head -1 | cut -d'"' -f4)
  curl -fL -H "User-Agent: pfotenfreunde-testserver" -o paper.jar "$URL"
fi

JAR=$(ls "$ROOT"/build/libs/Pfotenfreunde-*.jar 2>/dev/null | head -1)
if [ -z "$JAR" ]; then
  echo "ℹ️  Plugin noch nicht gebaut – baue jetzt …"
  (cd "$ROOT" && chmod +x gradlew && ./gradlew build -q)
  JAR=$(ls "$ROOT"/build/libs/Pfotenfreunde-*.jar | head -1)
fi
rm -f plugins/Pfotenfreunde-*.jar
cp "$JAR" plugins/

if ! grep -q "eula=true" eula.txt 2>/dev/null; then
  echo
  echo "Für den Server musst du die Minecraft-EULA akzeptieren: https://aka.ms/MinecraftEULA"
  read -r -p "EULA akzeptieren? (ja/nein) " ANSWER
  if [ "$ANSWER" != "ja" ]; then echo "Abgebrochen."; exit 1; fi
  echo "eula=true" > eula.txt
fi
[ -f server.properties ] || printf "online-mode=true\nmotd=Pfotenfreunde Testserver\n" > server.properties

echo "🐶 Starte Testserver – verbinde dich mit: localhost"
"$JAVA" -Xms1G -Xmx2G -jar paper.jar --nogui
