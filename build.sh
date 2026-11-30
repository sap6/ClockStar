#!/usr/bin/env bash
set -euo pipefail

PROJ="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="$(ls -d "$SDK"/build-tools/36.* 2>/dev/null | sort -V | tail -n 1)"
PLATFORM="$SDK/platforms/android-36/android.jar"
JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")}"

cd "$PROJ"
rm -rf build dist
mkdir -p build/gen build/obj build/dex dist

if [ ! -f "$PROJ/release.keystore" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -v \
    -keystore "$PROJ/release.keystore" -alias clockstar \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android123 -keypass android123 \
    -dname "CN=ClockStar" >/dev/null 2>&1
fi

LIB_CP="$PLATFORM"
for j in "$PROJ"/libs/*.jar; do
  [ -f "$j" ] && LIB_CP="$LIB_CP:$j"
done

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml --java build/gen -o build/unaligned.apk build/res.zip
"$JAVA_HOME/bin/javac" --release 17 -cp "$LIB_CP" -d build/obj build/gen/com/clockstar/R.java src/com/clockstar/*.java
"$BT/d8" --release --min-api 35 --lib "$PLATFORM" --output build/dex build/obj/com/clockstar/*.class libs/*.jar
(cd build/dex && zip -q -9 ../unaligned.apk classes*.dex)
"$BT/zipalign" -f -p 4 build/unaligned.apk build/aligned.apk
"$JAVA_HOME/bin/java" -jar "$BT/lib/apksigner.jar" sign \
  --ks "$PROJ/release.keystore" --ks-pass pass:android123 --key-pass pass:android123 \
  --out dist/clockstar-v1.0.0.apk build/aligned.apk
ls -lh dist/clockstar-v1.0.0.apk
