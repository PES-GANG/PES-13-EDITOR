#!/bin/sh
# Builds dist/PES2013.Editor.<VERSION>.AIo.jar (JDK 8+).
set -e
cd "$(dirname "$0")"
V=$(cat VERSION)
rm -rf build/classes && mkdir -p build/classes/editor dist
javac --release 8 -encoding UTF-8 -nowarn -d build/classes src/editor/*.java 2>/dev/null || javac -source 8 -target 8 -encoding UTF-8 -nowarn -d build/classes src/editor/*.java
printf '%s' "$V" > build/classes/editor/version.txt
cp src/editor/*.txt build/classes/editor/
# Kitserver 13.4 (third-party, redistributed unmodified under its license) is bundled for Tools > Kitserver
cp -r resources/kitserver build/classes/kitserver
(cd resources/kitserver && find . -type f | sed 's#^\./##' | sort) > build/classes/kitserver/files.txt
printf 'Main-Class: editor.Editor\n' > build/manifest.txt
jar cfm "dist/PES2013.Editor.$V.AIo.jar" build/manifest.txt -C build/classes .
echo "dist/PES2013.Editor.$V.AIo.jar"
