#!/bin/sh
# Pfotenfreunde bauen (macOS / Linux). Benötigt Java 25.
cd "$(dirname "$0")"
chmod +x ./gradlew
./gradlew build && echo "Fertig: $(ls build/libs/*.jar)"
