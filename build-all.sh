#!/usr/bin/env bash
# Builds the mod for every Minecraft version in versions/ and copies the jars into dist/.
set -euo pipefail
cd "$(dirname "$0")"
for file in versions/*.properties; do
	mc="$(basename "$file" .properties)"
	./gradlew build dist -Pmc="$mc"
done
ls -1 dist/
