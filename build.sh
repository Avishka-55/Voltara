#!/usr/bin/env bash
# Voltara build script — plain Java, Android SDK command-line tools only.
# Required environment:
#   ANDROID_JAR  path to android.jar (API 34 platform)
#   KEYSTORE     path to your signing keystore
#   KEY_ALIAS    key alias in the keystore
#   KEY_PASS     keystore/key password
# Optional:
#   BUILD_TOOLS  path to build-tools directory (aapt2, d8, zipalign, apksigner)
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_JAR:?set ANDROID_JAR to android.jar}"
: "${KEYSTORE:?set KEYSTORE to your keystore}"
: "${KEY_ALIAS:?set KEY_ALIAS}"
: "${KEY_PASS:?set KEY_PASS}"
BT="${BUILD_TOOLS:-}"
AAPT2="${BT:+$BT/}aapt2"; D8="${BT:+$BT/}d8"; ZIPALIGN="${BT:+$BT/}zipalign"; APKSIGNER="${BT:+$BT/}apksigner"

rm -rf build && mkdir -p build/classes build/dex
"$AAPT2" compile --dir res -o build/res.zip
"$AAPT2" link -o build/base.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml build/res.zip
javac -encoding UTF-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d build/classes src/dev/avishka/voltara/*.java
"$D8" --lib "$ANDROID_JAR" --output build/dex $(find build/classes -name '*.class')
cd build && zip -q base.apk -j dex/classes.dex && cd ..
"$ZIPALIGN" -f 4 build/base.apk build/aligned.apk
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-key-alias "$KEY_ALIAS" \
  --ks-pass "pass:$KEY_PASS" --key-pass "pass:$KEY_PASS" \
  --out Voltara.apk build/aligned.apk
echo "Built Voltara.apk"
