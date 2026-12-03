#!/usr/bin/env bash
set -euo pipefail

PROJ="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
if [ -n "${ANDROID_SDK_ROOT:-}" ]; then
  SDK="$ANDROID_SDK_ROOT"
elif [ -n "${ANDROID_HOME:-}" ]; then
  SDK="$ANDROID_HOME"
elif [ -d "$HOME/Android/Sdk" ]; then
  SDK="$HOME/Android/Sdk"
else
  SDK="/opt/android-sdk"
fi
BT="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -n 1)"
PLATFORM="$SDK/platforms/android-36/android.jar"
if [ -z "${JAVA_HOME:-}" ]; then
  if command -v javac >/dev/null 2>&1; then
    JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
  else
    JAVA_HOME="$(ls -d "$HOME"/.gradle/jdks/* 2>/dev/null | head -n 1 || true)"
  fi
fi
VERSION="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' "$PROJ/AndroidManifest.xml")"
APK_OUT="dist/ClockStar-v${VERSION:-1.0.0}.apk"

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
LIB_JARS=()
for j in "$PROJ"/libs/*.jar; do
  if [ -f "$j" ]; then
    LIB_CP="$LIB_CP:$j"
    LIB_JARS+=("$j")
  fi
done

"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml --java build/gen -o build/unaligned.apk build/res.zip
"$JAVA_HOME/bin/javac" --release 17 -cp "$LIB_CP" -d build/obj build/gen/com/clockstar/R.java src/com/clockstar/*.java
"$BT/d8" --release --min-api 35 --lib "$PLATFORM" --output build/dex build/obj/com/clockstar/*.class "${LIB_JARS[@]}"
(cd build/dex && zip -q -9 ../unaligned.apk classes*.dex)
"$BT/zipalign" -f -p 4 build/unaligned.apk build/aligned.apk
"$JAVA_HOME/bin/java" -jar "$BT/lib/apksigner.jar" sign \
  --ks "$PROJ/release.keystore" --ks-pass pass:android123 --key-pass pass:android123 \
  --out "$APK_OUT" build/aligned.apk
ls -lh "$APK_OUT"
