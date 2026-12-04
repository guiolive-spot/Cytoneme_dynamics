#!/usr/bin/env bash
# Headful GUI smoke test under Xvfb. Usage: tools/smoke/run-smoke.sh [image.tif]
# Writes measurement files to a temporary work dir and docs/screenshot.png.
set -euo pipefail
HERE="$(cd "$(dirname "$0")/../.." && pwd)"
IJ_JAR="${IJ_JAR:-$HOME/.m2/repository/net/imagej/ij/1.54f/ij-1.54f.jar}"
JAR="$HERE/target/Cytoneme_Analyzer-2.0.0.jar"
IMG="${1:-$HERE/../Image_sample/Wild type_Sample_1.tif}"
WORK="${WORK:-$(mktemp -d)}"
OUT="$(mktemp -d)"
javac -d "$OUT" -cp "$IJ_JAR:$JAR" "$HERE/tools/smoke/GuiSmokeTest.java"
xvfb-run -a -s "-screen 0 1600x1000x24" \
  java -Xmx2g ${JAVA_OPTS:-} -cp "$IJ_JAR:$JAR:$OUT" GuiSmokeTest "$IMG" "$WORK" "$HERE/docs/screenshot.png" "$JAR"
