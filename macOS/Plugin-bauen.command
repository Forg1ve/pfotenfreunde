#!/bin/bash
# Pfotenfreunde – Plugin auf dem Mac bauen (Doppelklick im Finder).
# Ergebnis: build/libs/Pfotenfreunde-<version>.jar
set -e
cd "$(dirname "$0")/.."

find_java() {
  if [ -n "$JAVA_HOME" ] && "$JAVA_HOME/bin/java" -version 2>&1 | grep -q 'version "2[5-9]'; then return 0; fi
  if [ -x /usr/libexec/java_home ] && JH=$(/usr/libexec/java_home -v 25+ 2>/dev/null); then export JAVA_HOME="$JH"; return 0; fi
  return 1
}

if ! find_java; then
  echo "❌ Java 25 wurde nicht gefunden."
  echo "   Installiere es z. B. mit Homebrew:   brew install --cask temurin@25"
  echo "   oder lade es von https://adoptium.net (macOS, aarch64 für Apple Silicon / x64 für Intel)."
  read -r -p "Enter zum Schließen …"
  exit 1
fi

echo "☕ Java: $JAVA_HOME"
chmod +x ./gradlew
./gradlew build
echo
echo "✅ Fertig: $(ls build/libs/*.jar)"
open build/libs 2>/dev/null || true
read -r -p "Enter zum Schließen …"
