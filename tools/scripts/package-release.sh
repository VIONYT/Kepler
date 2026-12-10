#!/bin/sh
# Packs the release zips from the Gradle distributions (used by .github/workflows/ci.yml and pre-release.yml).
# Run from the repository root after ./gradlew distZip:  tools/scripts/package-release.sh v1.33 [output-dir]
#
# Kepler-<tag>.zip      Kepler-Server/: kepler.jar, lib/, run.sh/.bat, tools/snowstorm_maps (read at runtime),
#                       tools/kepler.sql and tools/migrations (database setup and upgrades), README, LICENSE
# Kepler-Web-<tag>.zip  Kepler-Web/: lib/, run-web.sh/.bat, tools/www-tpl, tools/www, README, LICENSE
# SHA256SUMS.txt        checksums of both zips
set -eu

TAG=${1:?usage: tools/scripts/package-release.sh <tag> [output-dir]}
OUT=${2:-release}
SERVER_DIST=Kepler-Server/build/distributions/Kepler-Server.zip
WEB_DIST=Kepler-Web/build/distributions/Kepler-Web.zip

for f in "$SERVER_DIST" "$WEB_DIST"; do
    [ -f "$f" ] || { echo "$f is missing, run ./gradlew distZip first" >&2; exit 1; }
done

WORK="$OUT/work"
rm -rf "$WORK" "$OUT/Kepler-$TAG.zip" "$OUT/Kepler-Web-$TAG.zip" "$OUT/SHA256SUMS.txt"
mkdir -p "$WORK"
unzip -q "$SERVER_DIST" -d "$WORK"
unzip -q "$WEB_DIST" -d "$WORK"

# Game server: the layout tools/scripts/run.sh expects (kepler.jar next to lib/); the folder keeps the name of the
# Gradle distribution, so the README steps for ../hotel/Kepler-Server apply to the unpacked zip as well
S="$WORK/Kepler-Server"
rm -rf "$S/bin"
mkdir -p "$S/tools"
mv "$S/lib/Kepler-Server.jar" "$S/kepler.jar"
cp tools/scripts/run.sh tools/scripts/run.bat "$S/"
cp -R tools/snowstorm_maps tools/migrations "$S/tools/"
cp tools/kepler.sql "$S/tools/"

# Website: the Gradle start scripts in bin/ are replaced by run-web.sh/.bat
W="$WORK/Kepler-Web"
rm -rf "$W/bin"
cp tools/scripts/run-web.sh tools/scripts/run-web.bat "$W/"

for d in "$S" "$W"; do
    cp LICENSE.txt README.md README.de.md "$d/"
done
chmod +x "$S/run.sh" "$W/run-web.sh"

(cd "$WORK" && zip -qr "../Kepler-$TAG.zip" Kepler-Server && zip -qr "../Kepler-Web-$TAG.zip" Kepler-Web)
rm -rf "$WORK"
(cd "$OUT" && sha256sum "Kepler-$TAG.zip" "Kepler-Web-$TAG.zip" > SHA256SUMS.txt)
echo "Packed $OUT/Kepler-$TAG.zip, $OUT/Kepler-Web-$TAG.zip and $OUT/SHA256SUMS.txt"
